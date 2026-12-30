package com.loadtest.util;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.loadtest.metrics.JMeterReportData;
import com.loadtest.metrics.JMeterSummaryRow;
import com.loadtest.metrics.SampleResultRecord;
import com.loadtest.metrics.LiveMetricsCollector;
import com.loadtest.metrics.StepSummaryStat;
import java.io.BufferedWriter;
import java.io.BufferedReader;
import java.util.ArrayList;
import com.loadtest.model.VUserConfig;

import java.io.File;
import java.nio.file.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.LinkedHashMap;
import java.nio.charset.StandardCharsets;

/** SurrealDB stores completed runs; the local JSONL file is only a bounded-memory write spool. */
public final class TestRunStorage {
    private static final String REQUEST_PAYLOAD_PREFIX = "json64_";
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
            .setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY);
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private static SurrealRunRepository repository;

    private static synchronized SurrealRunRepository database() throws Exception {
        if (repository == null) repository = new SurrealRunRepository();
        return repository;
    }

    public static Path directory() {
        return Paths.get(System.getProperty("echoload.history.directory",
                Paths.get(System.getProperty("user.home"), ".echoload", "history").toString()));
    }

    public static File save(Run run) throws Exception {
        return saveToDatabase(run, true);
    }

    /**
     * Used by GUI: attempts SurrealDB first; if SurrealDB binary is not installed locally,
     * falls back to saving a local JSON report in ~/.echoload/history so Case Reports always work out of the box.
     */
    public static File saveFromGui(Run run) throws Exception {
        try {
            return saveToDatabase(run, true);
        } catch (Exception dbEx) {
            String msg = dbEx.getMessage() != null ? dbEx.getMessage() : "";
            if (msg.contains("SurrealDB is not installed") || msg.contains("Cannot connect to SurrealDB")) {
                Files.createDirectories(directory());
                run.storageId = null;
                String fileName = "run_" + run.startedAt + "_" + safeName(run.caseName != null && !run.caseName.isBlank() ? run.caseName : run.projectName) + ".json";
                File target = directory().resolve(fileName).toFile();
                MAPPER.writeValue(target, run);
                return target;
            }
            throw dbEx;
        }
    }

    private static File saveToDatabase(Run run, boolean removeSpool) throws Exception {
        if (run.report == null) throw new IllegalArgumentException("A completed report is required");
        if (run.recordLogError != null) throw new IllegalStateException("Request history is incomplete: " + run.recordLogError);
        if (run.storageId == null) run.storageId = "r_" + UUID.randomUUID().toString().replace("-", "");
        SurrealRunRepository db = database();
        long sequence = 0;
        Path spool = run.recordLog == null ? null : recordLogPath(run.recordLog);
        if (spool != null) {
            List<Map<String, Object>> batch = new ArrayList<>();
            int batchBytes = 0;
            try (BufferedReader reader = Files.newBufferedReader(spool)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("key", run.storageId + "_" + sequence);
                    row.put("sequence", sequence++);
                    // JSON RPC can interpret strings such as "Connection: keep-alive..."
                    // as SurrealDB record IDs. Preserve the exact JSONL record as opaque text.
                    String payload = REQUEST_PAYLOAD_PREFIX
                            + Base64.getEncoder().encodeToString(line.getBytes(StandardCharsets.UTF_8));
                    row.put("payload", payload);
                    batch.add(row);
                    batchBytes += payload.length();
                    if (batch.size() >= 100 || batchBytes >= 512 * 1024) {
                        saveRequestBatch(db, run.storageId, batch);
                        batch.clear(); batchBytes = 0;
                    }
                }
                if (!batch.isEmpty()) saveRequestBatch(db, run.storageId, batch);
            }
            if (sequence != run.report.getTotalSamples()) {
                throw new IllegalStateException("Request log contains " + sequence + " records; report contains " + run.report.getTotalSamples());
            }
        }
        JsonNode counts = db.query("SELECT count() AS count FROM echoload_request WHERE runId = $runId GROUP ALL;",
                Map.of("runId", run.storageId));
        long storedCount = counts.isEmpty() ? 0 : counts.get(0).path("count").asLong();
        if (storedCount != sequence) throw new IllegalStateException("SurrealDB request count verification failed");
        run.storedRequestCount = storedCount;
        ObjectNode content = MAPPER.createObjectNode();
        content.put("runId", run.storageId); content.put("startedAt", run.startedAt); content.put("finishedAt", run.finishedAt);
        content.put("projectName", run.projectName); content.put("status", run.status); content.put("error", run.error);
        content.put("caseId", run.caseId == null ? "" : run.caseId);
        content.put("caseName", run.caseName == null ? "" : run.caseName);
        content.put("moduleName", run.moduleName == null ? "" : run.moduleName);
        content.put("runMode", run.runMode == null || run.runMode.isBlank() ? "LOAD_TEST" : run.runMode);
        content.put("environmentName", run.environmentName == null ? "" : run.environmentName);
        content.put("testDataName", run.testDataName == null ? "" : run.testDataName);
        content.put("loadProfile", run.loadProfile == null ? "Fixed" : run.loadProfile);
        content.put("vus", run.configuration == null ? 0 : run.configuration.getThreadCount());
        content.put("requests", run.report.getTotalSamples()); content.put("failures", run.report.getTotalFail());
        content.put("avgLatency", run.report.getAvgLatency()); content.put("tps", run.report.getOverallTps());
        content.put("storedRequestCount", storedCount);
        ObjectNode payload = MAPPER.valueToTree(run);
        payload.putNull("recordLog");
        content.set("payload", payload);
        // Publish the run only after every request is durably stored. Deterministic IDs make retries idempotent.
        db.query("UPSERT type::record('echoload_run', $runId) CONTENT $content RETURN NONE;",
                Map.of("runId", run.storageId, "content", content));
        JsonNode verification = db.query("SELECT requests, storedRequestCount, payload.version AS version FROM type::record('echoload_run', $runId);",
                Map.of("runId", run.storageId));
        if (verification.size() != 1 || verification.get(0).path("version").asInt() != 1
                || verification.get(0).path("requests").asLong() != run.report.getTotalSamples()
                || verification.get(0).path("storedRequestCount").asLong() != storedCount) {
            throw new IllegalStateException("SurrealDB report verification failed; results retained");
        }
        if (removeSpool && spool != null) {
            // A cleanup failure must not turn a committed run into a failed save.
            try { Files.deleteIfExists(spool); } catch (java.io.IOException ignored) { }
        }
        return databaseHandle(run.storageId);
    }

    private static void saveRequestBatch(SurrealRunRepository db, String id, List<Map<String, Object>> batch) throws Exception {
        db.query("BEGIN TRANSACTION; FOR $item IN $items { "
                + "UPSERT type::record('echoload_request', $item.key) CONTENT "
                + "{runId: $runId, sequence: $item.sequence, payload: $item.payload} RETURN NONE; "
                + "}; COMMIT TRANSACTION; RETURN true;", Map.of("runId", id, "items", batch));
    }

    private static File databaseHandle(String id) { return directory().resolve(id + ".surreal").toFile(); }

    public static boolean isDatabaseRun(File file) { return file != null && file.getName().endsWith(".surreal"); }

    public static String sourceLabel(File file) { return isDatabaseRun(file) ? "SurrealDB: " + file.getName().replace(".surreal", "") : "Local: " + file.getName(); }

    public static File importLegacy(File file) throws Exception {
        if (isDatabaseRun(file)) return file;
        Run run = load(file);
        run.storageId = "r_" + UUID.nameUUIDFromBytes(file.getCanonicalPath().getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
        return saveToDatabase(run, false);
    }

    public static List<Entry> listEntries(int page, int size, boolean legacy) throws Exception {
        if (page < 0 || size < 1 || size > 200) throw new IllegalArgumentException("Invalid history page");
        List<Entry> entries = new ArrayList<>();
        if (legacy) {
            List<File> files = list();
            long offset = (long) page * size;
            for (int i = (int) Math.min(offset, files.size()); i < Math.min(offset + size + 1, files.size()); i++) {
                File file = files.get(i);
                try { entries.add(readEntry(file)); }
                catch (Exception e) {
                    Entry entry = new Entry(); entry.file = file; entry.projectName = file.getName(); entry.status = "UNREADABLE";
                    entry.error = e.getMessage(); entries.add(entry);
                }
            }
            return entries;
        }
        JsonNode rows = database().query("SELECT runId, startedAt, finishedAt, projectName, status, error, "
                + "caseId, caseName, moduleName, runMode, environmentName, testDataName, loadProfile, "
                + "vus, requests, failures, avgLatency, tps "
                + "FROM echoload_run ORDER BY startedAt DESC, runId DESC LIMIT $limit START $offset;",
                Map.of("limit", size + 1, "offset", (long) page * size));
        for (JsonNode row : rows) {
            Entry entry = new Entry(); entry.file = databaseHandle(row.path("runId").asText());
            entry.startedAt = row.path("startedAt").asLong(); entry.finishedAt = row.path("finishedAt").asLong();
            entry.projectName = row.path("projectName").asText(""); entry.status = row.path("status").asText("");
            entry.error = row.path("error").isNull() ? null : row.path("error").asText(null);
            entry.caseId = row.path("caseId").asText("");
            entry.caseName = row.path("caseName").asText("");
            entry.moduleName = row.path("moduleName").asText("");
            entry.runMode = row.path("runMode").asText("LOAD_TEST");
            entry.environmentName = row.path("environmentName").asText("");
            entry.testDataName = row.path("testDataName").asText("");
            entry.loadProfile = row.path("loadProfile").asText("Fixed");
            entry.vus = row.path("vus").asInt();
            entry.requests = row.path("requests").asLong(); entry.failures = row.path("failures").asLong();
            entry.avgLatency = row.path("avgLatency").asDouble(); entry.tps = row.path("tps").asDouble();
            entries.add(entry);
        }
        return entries;
    }

    /**
     * Loads history from SurrealDB (if available) merged with any local JSON runs, sorted newest first.
     */
    public static List<Entry> listAllAvailableEntries(int maxLimit) {
        List<Entry> combined = new ArrayList<>();
        try {
            combined.addAll(listEntries(0, Math.min(200, maxLimit), false));
        } catch (Exception ignored) {
            // SurrealDB may not be installed; continue with local JSON files
        }
        try {
            for (File f : list()) {
                try {
                    Entry e = readEntry(f);
                    combined.add(e);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
        combined.sort(Comparator.comparingLong((Entry e) -> e.startedAt).reversed());
        if (combined.size() > maxLimit) {
            return new ArrayList<>(combined.subList(0, maxLimit));
        }
        return combined;
    }

    public static List<File> list() throws Exception {
        if (!Files.isDirectory(directory())) return List.of();
        try (var paths = Files.list(directory())) {
            return paths.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .map(Path::toFile).toList();
        }
    }

    public static Run load(File file) throws Exception {
        if (isDatabaseRun(file)) {
            String id = file.getName().substring(0, file.getName().length() - ".surreal".length());
            JsonNode rows = database().query("SELECT VALUE payload FROM type::record('echoload_run', $runId);", Map.of("runId", id));
            if (rows.size() != 1) throw new IllegalArgumentException("Saved test is not present in SurrealDB");
            Run run = MAPPER.treeToValue(rows.get(0), Run.class);
            if (run.version != 1 || run.report == null) throw new IllegalArgumentException("Invalid SurrealDB test history");
            return run;
        }
        Run run = MAPPER.readValue(file, Run.class);
        if (run.version != 1 || run.report == null) throw new IllegalArgumentException("Unsupported or invalid test history");
        return run;
    }

    public static void captureMonitor(Run run, LiveMetricsCollector collector) {
        run.totalBytes = collector.getSnapshot().totalBytes;
        for (StepSummaryStat stat : collector.getStepSummaries()) {
            run.report.getRows().stream().filter(row -> row.getLabel().equals(stat.getStepName())).findFirst().ifPresent(row -> {
                Endpoint endpoint = new Endpoint();
                endpoint.row = row; endpoint.method = stat.getMethod(); endpoint.url = stat.getUrl(); endpoint.bytes = stat.getTotalBytes();
                run.endpoints.add(endpoint);
            });
        }
        for (LiveMetricsCollector.SecondBucket bucket : collector.getSecondBuckets().values()) {
            MonitorPoint point = new MonitorPoint();
            point.epochSec = bucket.getSecondEpoch(); point.vu = bucket.getMaxActiveThreads();
            point.latency = bucket.getAvgLatency(); point.tps = bucket.getTotalRequests();
            point.failureRate = bucket.getTotalRequests() == 0 ? 0 : 100.0 * bucket.getFailCount() / bucket.getTotalRequests();
            run.monitorPoints.add(point);
        }
    }

    public static RecordLog startRecordLog() throws Exception {
        Files.createDirectories(directory());
        return new RecordLog(Files.createTempFile(directory(), "requests-", ".jsonl"));
    }

    public static class RecordLog implements AutoCloseable {
        public final String name;
        private final BufferedWriter writer;
        public String error;
        private RecordLog(Path path) throws Exception { name = path.getFileName().toString(); writer = Files.newBufferedWriter(path); }
        public synchronized void append(SampleResultRecord record) {
            if (error != null) return;
            try { writer.write(MAPPER.writeValueAsString(record)); writer.newLine(); }
            catch (Exception e) { error = e.toString(); }
        }
        @Override public synchronized void close() throws Exception { writer.close(); }
    }

    public static List<SampleResultRecord> readRecordPage(Run run, int page, int pageSize) throws Exception {
        if (page < 0 || pageSize < 1 || pageSize > 500) throw new IllegalArgumentException("Invalid request page");
        List<SampleResultRecord> records = new ArrayList<>();
        if (run.storageId != null) {
            long offset = (long) page * pageSize;
            JsonNode rows = database().query("SELECT sequence, payload FROM echoload_request WHERE runId = $runId "
                    + "AND sequence >= $offset AND sequence < $end ORDER BY sequence LIMIT $limit;",
                    Map.of("runId", run.storageId, "offset", offset, "end", offset + pageSize, "limit", pageSize));
            for (JsonNode row : rows) {
                JsonNode payload = row.get("payload");
                if (payload != null && payload.isTextual()
                        && payload.textValue().startsWith(REQUEST_PAYLOAD_PREFIX)) {
                    byte[] json = Base64.getDecoder().decode(payload.textValue().substring(REQUEST_PAYLOAD_PREFIX.length()));
                    records.add(MAPPER.readValue(json, SampleResultRecord.class));
                } else {
                    records.add(MAPPER.treeToValue(payload, SampleResultRecord.class));
                }
            }
            return records;
        }
        if (run.recordLog == null) return records;
        Path log = recordLogPath(run.recordLog);
        if (!Files.exists(log)) return records;
        try (BufferedReader reader = Files.newBufferedReader(log)) {
            long skip = (long) Math.max(0, page) * pageSize;
            String line;
            while (skip-- > 0 && reader.readLine() != null) { }
            while (records.size() < pageSize && (line = reader.readLine()) != null) records.add(MAPPER.readValue(line, SampleResultRecord.class));
        }
        return records;
    }

    private static Path recordLogPath(String name) {
        Path log = directory().resolve(name).normalize();
        if (!log.getParent().equals(directory().normalize())) throw new IllegalArgumentException("Invalid request log path");
        return log;
    }

    public static class Endpoint {
        public JMeterSummaryRow row;
        public String method = "", url = "";
        public long bytes;
    }

    public static class MonitorPoint {
        public long epochSec;
        public double vu, latency, tps, failureRate;
    }

    /** Read only list columns, skipping chart arrays and detailed report rows. */
    public static Entry readEntry(File file) throws Exception {
        Entry entry = new Entry();
        entry.file = file;
        int version = 0;
        boolean hasReport = false;
        try (JsonParser parser = MAPPER.getFactory().createParser(file)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) throw new IllegalArgumentException("Invalid history file");
            while (parser.nextToken() == JsonToken.FIELD_NAME) {
                String key = parser.currentName();
                parser.nextToken();
                switch (key) {
                    case "version" -> version = parser.getIntValue();
                    case "startedAt" -> entry.startedAt = parser.getLongValue();
                    case "finishedAt" -> entry.finishedAt = parser.getLongValue();
                    case "projectName" -> entry.projectName = parser.getValueAsString();
                    case "caseId" -> entry.caseId = parser.getValueAsString("");
                    case "caseName" -> entry.caseName = parser.getValueAsString("");
                    case "moduleName" -> entry.moduleName = parser.getValueAsString("");
                    case "runMode" -> entry.runMode = parser.getValueAsString("LOAD_TEST");
                    case "environmentName" -> entry.environmentName = parser.getValueAsString("");
                    case "testDataName" -> entry.testDataName = parser.getValueAsString("");
                    case "loadProfile" -> entry.loadProfile = parser.getValueAsString("Fixed");
                    case "status" -> entry.status = parser.getValueAsString();
                    case "error" -> entry.error = parser.getValueAsString();
                    case "configuration" -> {
                        if (parser.currentToken() == JsonToken.START_OBJECT) {
                            while (parser.nextToken() == JsonToken.FIELD_NAME) {
                                String configKey = parser.currentName();
                                parser.nextToken();
                                if ("threadCount".equals(configKey)) entry.vus = parser.getIntValue();
                                parser.skipChildren();
                            }
                        }
                    }
                    case "report" -> {
                        if (parser.currentToken() == JsonToken.START_OBJECT) {
                            hasReport = true;
                            while (parser.nextToken() == JsonToken.FIELD_NAME) {
                                String metric = parser.currentName();
                                parser.nextToken();
                                switch (metric) {
                                    case "totalSamples" -> entry.requests = parser.getLongValue();
                                    case "totalFail" -> entry.failures = parser.getLongValue();
                                    case "avgLatency" -> entry.avgLatency = parser.getDoubleValue();
                                    case "overallTps" -> entry.tps = parser.getDoubleValue();
                                    default -> parser.skipChildren();
                                }
                            }
                        }
                    }
                    default -> parser.skipChildren();
                }
            }
            if (parser.currentToken() != JsonToken.END_OBJECT || version != 1 || !hasReport || entry.status == null) {
                throw new IllegalArgumentException("Unsupported or invalid test history");
            }
        }
        return entry;
    }

    public static class Entry {
        public File file;
        public long startedAt, finishedAt, requests, failures;
        public String projectName, status, error;
        public String caseId = "", caseName = "", moduleName = "", runMode = "LOAD_TEST", environmentName = "", testDataName = "", loadProfile = "Fixed";
        public int vus;
        public double avgLatency, tps;
        public String timestamp() { return FORMAT.format(Instant.ofEpochMilli(startedAt)); }
        public String endTimestamp() { return finishedAt > 0 ? FORMAT.format(Instant.ofEpochMilli(finishedAt)) : "-"; }
        public long durationSeconds() { return Math.max(0, (finishedAt - startedAt) / 1000); }
        public long durationMinutesDisplay() {
            long sec = durationSeconds();
            return sec >= 60 ? Math.round(sec / 60.0) : Math.max(1, sec);
        }
        public double passRatePct() {
            return requests <= 0 ? 100.0 : 100.0 * (requests - failures) / requests;
        }
        public double apiPassRatePct() {
            return passRatePct();
        }
        public boolean isPassed() {
            return failures == 0 && !"FAILED".equalsIgnoreCase(status) && !"ERROR".equalsIgnoreCase(status);
        }
        public String displayReportName() {
            if (caseName != null && !caseName.isBlank()) return caseName;
            return projectName != null ? projectName : "Test Run";
        }
        public String displayCaseName() {
            return displayReportName();
        }
    }

    private static String safeName(String name) {
        String safe = name == null ? "project" : name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_");
        return safe.substring(0, Math.min(60, safe.length()));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Run {
        public int version = 1;
        public String storageId;
        public long storedRequestCount;
        public long startedAt;
        public long finishedAt;
        public String projectName;
        public String caseId = "";
        public String caseName = "";
        public String moduleName = "";
        public String runMode = "LOAD_TEST";
        public String environmentName = "";
        public String testDataName = "";
        public String loadProfile = "Fixed";
        public String status;
        public String error;
        public VUserConfig configuration;
        public JMeterReportData report;
        public long totalBytes;
        public String recordLog;
        public String recordLogError;
        public List<Endpoint> endpoints = new ArrayList<>();
        public List<MonitorPoint> monitorPoints = new ArrayList<>();

        public String description() {
            String title = (caseName != null && !caseName.isBlank()) ? caseName : projectName;
            return FORMAT.format(Instant.ofEpochMilli(startedAt)) + " | " + title + " | " + status
                    + " | " + (configuration == null ? 0 : configuration.getThreadCount()) + " VU"
                    + (configuration == null ? "" : " | ramp " + configuration.getRampUpSeconds() + "s | "
                        + (configuration.isDurationBased() ? "duration " + configuration.getDurationSeconds() + "s"
                            : "loops " + configuration.getLoopCount()))
                    + " | " + report.getTotalSamples() + " requests | "
                    + Math.max(0, (finishedAt - startedAt) / 1000) + "s";
        }
    }
}
