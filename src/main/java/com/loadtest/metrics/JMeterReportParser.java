package com.loadtest.metrics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class JMeterReportParser {
    private static final ObjectMapper mapper = new ObjectMapper();

    public static JMeterReportData parseReportDirectoryOrFile(File target) {
        if (target == null || !target.exists()) {
            return null;
        }

        File jsonFile = target;
        File reportDir = target.isDirectory() ? target : target.getParentFile();

        if (target.isDirectory()) {
            jsonFile = new File(target, "statistics.json");
            if (!jsonFile.exists()) {
                File sub = new File(target, "html-report/statistics.json");
                if (sub.exists()) {
                    jsonFile = sub;
                    reportDir = sub.getParentFile();
                } else {
                    File sub2 = new File(target, "report/html-report/statistics.json");
                    if (sub2.exists()) {
                        jsonFile = sub2;
                        reportDir = sub2.getParentFile();
                    }
                }
            }
        }

        if (!jsonFile.exists() || !jsonFile.isFile()) {
            return null;
        }

        JMeterReportData data = parseStatisticsJson(jsonFile);
        if (data != null && reportDir != null) {
            File indexHtml = new File(reportDir, "index.html");
            if (indexHtml.exists()) {
                data.setHtmlReportFile(indexHtml);
            }

            File jsFile = new File(reportDir, "content/js/dashboard.js");
            if (jsFile.exists()) {
                parseDashboardJs(jsFile, data);
            }

            File graphJs = new File(reportDir, "content/js/graph.js");
            if (graphJs.exists()) {
                parseGraphJs(graphJs, data);
            }
        }
        return data;
    }

    public static JMeterReportData parseStatisticsJson(File jsonFile) {
        try {
            JsonNode root = mapper.readTree(jsonFile);
            JMeterReportData reportData = new JMeterReportData();
            reportData.setReportSource("JMeter HTML Report: " + jsonFile.getParentFile().getName());

            Iterator<String> fieldNames = root.fieldNames();
            while (fieldNames.hasNext()) {
                String key = fieldNames.next();
                JsonNode node = root.get(key);
                if (node == null || !node.isObject()) continue;

                String tx = node.path("transaction").asText(key);
                long samples = node.path("sampleCount").asLong(0);
                long fail = node.path("errorCount").asLong(0);
                double errorPct = node.path("errorPct").asDouble(0.0);
                double avg = node.path("meanResTime").asDouble(0.0);
                long min = node.path("minResTime").asLong(0);
                long max = node.path("maxResTime").asLong(0);
                double median = node.path("medianResTime").asDouble(0.0);
                double p90 = node.path("pct1ResTime").asDouble(0.0);
                double p95 = node.path("pct2ResTime").asDouble(0.0);
                double p99 = node.path("pct3ResTime").asDouble(0.0);
                double tps = node.path("throughput").asDouble(0.0);
                double received = node.path("receivedKBytesPerSec").asDouble(0.0);
                double sent = node.path("sentKBytesPerSec").asDouble(0.0);
                boolean isTotal = "Total".equalsIgnoreCase(key) || "Total".equalsIgnoreCase(tx);

                JMeterSummaryRow row = new JMeterSummaryRow(
                        tx, samples, fail, errorPct, avg, min, max, median,
                        p90, p95, p99, tps, received, sent, isTotal
                );

                if (isTotal) {
                    reportData.setTotalRow(row);
                } else {
                    reportData.getRows().add(row);
                }
            }

            // If Total row exists, populate overall metrics from it
            JMeterSummaryRow total = reportData.getTotalRow();
            if (total != null) {
                reportData.setTotalSamples(total.getSamples());
                reportData.setTotalFail(total.getFail());
                reportData.setTotalPass(Math.max(0, total.getSamples() - total.getFail()));
                reportData.setFailPct(total.getErrorPct());
                reportData.setPassPct(100.0 - total.getErrorPct());
                reportData.setOverallTps(total.getThroughput());
                reportData.setAvgLatency(total.getAverage());
                reportData.setReceivedKBps(total.getReceivedKBps());
                reportData.setSentKBps(total.getSentKBps());
            }

            return reportData;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private static void parseDashboardJs(File jsFile, JMeterReportData data) {
        try {
            String content = Files.readString(jsFile.toPath());

            // 1. Extract APDEX
            Pattern apdexPattern = Pattern.compile("apdexTable.*?\"overall\"\\s*:\\s*\\{\\s*\"data\"\\s*:\\s*\\[\\s*([0-9.]+)\\s*,\\s*([0-9]+)\\s*,\\s*([0-9]+)", Pattern.DOTALL);
            Matcher apdexMatcher = apdexPattern.matcher(content);
            if (apdexMatcher.find()) {
                double apdex = Double.parseDouble(apdexMatcher.group(1));
                long t = Long.parseLong(apdexMatcher.group(2));
                long f = Long.parseLong(apdexMatcher.group(3));
                data.setApdexScore(apdex);
                data.setApdexT(t);
                data.setApdexF(f);
            }

            // 2. Extract Errors Table
            Pattern errorBlockPattern = Pattern.compile("errorsTable.*?\"items\"\\s*:\\s*\\[(.*?)\\]\\s*,\\s*function", Pattern.DOTALL);
            Matcher errorBlockMatcher = errorBlockPattern.matcher(content);
            if (errorBlockMatcher.find()) {
                String itemsBlock = errorBlockMatcher.group(1);
                Pattern itemPattern = Pattern.compile("\"data\"\\s*:\\s*\\[\\s*\"(.*?)\"\\s*,\\s*([0-9]+)\\s*,\\s*([0-9.]+)\\s*,\\s*([0-9.]+)\\s*\\]");
                Matcher itemMatcher = itemPattern.matcher(itemsBlock);
                while (itemMatcher.find()) {
                    String errType = itemMatcher.group(1);
                    long count = Long.parseLong(itemMatcher.group(2));
                    double pctInErrors = Double.parseDouble(itemMatcher.group(3));
                    double pctInAll = Double.parseDouble(itemMatcher.group(4));
                    data.getErrorItems().add(new JMeterErrorItem(errType, count, pctInErrors, pctInAll));
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static void parseGraphJs(File graphJs, JMeterReportData data) {
        try {
            String content = Files.readString(graphJs.toPath());

            // 1. Over Time: Response Times Over Time
            JsonNode rtNode = extractGraphJson(content, "responseTimesOverTimeInfos");
            if (rtNode != null) {
                double minX = rtNode.path("result").path("minX").asDouble(0);
                JsonNode seriesArray = rtNode.path("result").path("series");
                if (seriesArray.isArray()) {
                    for (JsonNode sNode : seriesArray) {
                        String label = sNode.path("label").asText();
                        JMeterChartSeries series = new JMeterChartSeries(label);
                        JsonNode dataPoints = sNode.path("data");
                        if (dataPoints.isArray()) {
                            for (JsonNode pt : dataPoints) {
                                if (pt.isArray() && pt.size() >= 2) {
                                    double epochMs = pt.get(0).asDouble();
                                    double val = pt.get(1).asDouble();
                                    double relSec = minX > 0 ? Math.max(0, (epochMs - minX) / 1000.0) : epochMs;
                                    String formatted = String.format("%02d:%02d", (long) relSec / 60, (long) relSec % 60);
                                    series.addPoint(relSec, val, formatted);
                                }
                            }
                        }
                        data.getResponseTimesOverTimeSeries().add(series);
                    }
                }
            }

            // 2. Throughput: Total TPS
            JsonNode totalTpsNode = extractGraphJson(content, "totalTPSInfos");
            if (totalTpsNode != null) {
                double minX = totalTpsNode.path("result").path("minX").asDouble(0);
                JsonNode seriesArray = totalTpsNode.path("result").path("series");
                if (seriesArray.isArray()) {
                    for (JsonNode sNode : seriesArray) {
                        String label = sNode.path("label").asText();
                        JMeterChartSeries series = new JMeterChartSeries(label);
                        if (label.contains("success")) {
                            series.setColor("#10b981");
                        } else if (label.contains("failure")) {
                            series.setColor("#ef4444");
                        }
                        JsonNode dataPoints = sNode.path("data");
                        if (dataPoints.isArray()) {
                            for (JsonNode pt : dataPoints) {
                                if (pt.isArray() && pt.size() >= 2) {
                                    double epochMs = pt.get(0).asDouble();
                                    double val = pt.get(1).asDouble();
                                    double relSec = minX > 0 ? Math.max(0, (epochMs - minX) / 1000.0) : epochMs;
                                    String formatted = String.format("%02d:%02d", (long) relSec / 60, (long) relSec % 60);
                                    series.addPoint(relSec, val, formatted);
                                }
                            }
                        }
                        data.getTotalTpsSeries().add(series);
                    }
                }
            }

            // Throughput: Per-step TPS
            JsonNode tpsNode = extractGraphJson(content, "transactionsPerSecondInfos");
            if (tpsNode != null) {
                double minX = tpsNode.path("result").path("minX").asDouble(0);
                JsonNode seriesArray = tpsNode.path("result").path("series");
                if (seriesArray.isArray()) {
                    for (JsonNode sNode : seriesArray) {
                        String label = sNode.path("label").asText();
                        JMeterChartSeries series = new JMeterChartSeries(label);
                        JsonNode dataPoints = sNode.path("data");
                        if (dataPoints.isArray()) {
                            for (JsonNode pt : dataPoints) {
                                if (pt.isArray() && pt.size() >= 2) {
                                    double epochMs = pt.get(0).asDouble();
                                    double val = pt.get(1).asDouble();
                                    double relSec = minX > 0 ? Math.max(0, (epochMs - minX) / 1000.0) : epochMs;
                                    String formatted = String.format("%02d:%02d", (long) relSec / 60, (long) relSec % 60);
                                    series.addPoint(relSec, val, formatted);
                                }
                            }
                        }
                        data.getThroughputSeries().add(series);
                    }
                }
            }

            // 3. Response Times: Percentiles
            JsonNode pctNode = extractGraphJson(content, "responseTimePercentilesInfos");
            if (pctNode != null) {
                JsonNode seriesArray = pctNode.path("result").path("series");
                if (seriesArray.isArray()) {
                    for (JsonNode sNode : seriesArray) {
                        String label = sNode.path("label").asText();
                        JMeterChartSeries series = new JMeterChartSeries(label);
                        JsonNode dataPoints = sNode.path("data");
                        if (dataPoints.isArray()) {
                            for (JsonNode pt : dataPoints) {
                                if (pt.isArray() && pt.size() >= 2) {
                                    double pct = pt.get(0).asDouble();
                                    double ms = pt.get(1).asDouble();
                                    series.addPoint(pct, ms, String.format("%.1f%%", pct));
                                }
                            }
                        }
                        data.getResponseTimePercentilesSeries().add(series);
                    }
                }
            }

            // 4. Response Times: Synthetic Distribution Overview
            JsonNode distNode = extractGraphJson(content, "syntheticResponseTimeDistributionInfos");
            if (distNode != null) {
                JsonNode seriesArray = distNode.path("result").path("series");
                long totalCount = data.getTotalSamples();
                if (seriesArray.isArray()) {
                    for (JsonNode sNode : seriesArray) {
                        String rawLabel = sNode.path("label").asText();
                        String label = rawLabel.replace("\n", " ").trim();
                        String color = sNode.path("color").asText();
                        JsonNode dataPoints = sNode.path("data");
                        long count = 0;
                        if (dataPoints.isArray() && dataPoints.size() > 0 && dataPoints.get(0).size() >= 2) {
                            count = (long) dataPoints.get(0).get(1).asDouble();
                        }
                        double pct = totalCount > 0 ? (count * 100.0 / totalCount) : 0.0;
                        data.getResponseTimeDistribution().add(new JMeterDistributionItem(label, count, pct, color));
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static JsonNode extractGraphJson(String content, String varName) {
        try {
            int varIdx = content.indexOf(varName + " =");
            if (varIdx == -1) {
                varIdx = content.indexOf(varName + "=");
            }
            if (varIdx == -1) return null;

            int dataIdx = content.indexOf("data:", varIdx);
            if (dataIdx == -1) return null;

            int braceIdx = content.indexOf('{', dataIdx);
            if (braceIdx == -1) return null;

            int depth = 0;
            int endIdx = -1;
            for (int i = braceIdx; i < content.length(); i++) {
                char c = content.charAt(i);
                if (c == '{') depth++;
                else if (c == '}') {
                    depth--;
                    if (depth == 0) {
                        endIdx = i;
                        break;
                    }
                }
            }

            if (endIdx != -1) {
                String json = content.substring(braceIdx, endIdx + 1);
                return mapper.readTree(json);
            }
        } catch (Exception ignored) {}
        return null;
    }

    public static JMeterReportData fromLiveCollector(LiveMetricsCollector collector, Map<String, Integer> orderMap) {
        JMeterReportData data = new JMeterReportData();
        data.setReportSource("Live Load Test Execution");

        List<StepSummaryStat> summaries = new ArrayList<>(collector.getStepSummaries());
        if (orderMap != null && !orderMap.isEmpty()) {
            summaries.sort(Comparator.comparingInt(s -> orderMap.getOrDefault(s.getStepName(), Integer.MAX_VALUE)));
        }

        long totalCount = 0;
        long totalFail = 0;
        long totalLatency = 0;
        long totalBytes = 0;
        long minAll = Long.MAX_VALUE;
        long maxAll = 0;
        List<Long> allResponseTimes = new ArrayList<>();
        Map<String, Long> errorCounts = new HashMap<>();

        for (StepSummaryStat s : summaries) {
            long count = s.getCount();
            long fail = s.getFailCount();
            totalCount += count;
            totalFail += fail;
            minAll = Math.min(minAll, s.getMinResponseTime());
            maxAll = Math.max(maxAll, s.getMaxResponseTime());
            totalBytes += s.getTotalBytes();

            JMeterSummaryRow row = new JMeterSummaryRow(
                    s.getStepName(),
                    count,
                    fail,
                    s.getErrorPercentage(),
                    s.getAverageResponseTime(),
                    s.getMinResponseTime(),
                    s.getMaxResponseTime(),
                    s.getMedian(),
                    s.getP90(),
                    s.getP95(),
                    s.getP99(),
                    s.getThroughput(),
                    s.getReceivedKBytesPerSec(),
                    s.getSentKBytesPerSec(),
                    false
            );
            data.getRows().add(row);
        }

        // Collect all records for global percentiles & error breakdown
        for (SampleResultRecord r : collector.getRecentRecords()) {
            allResponseTimes.add(r.getResponseTimeMs());
            if (!r.isSuccess()) {
                String code = r.getResponseCode();
                String msg = r.getMessage();
                String errKey = (code != null && !code.isBlank() && !"0".equals(code))
                        ? code + (msg != null && !msg.isBlank() ? " (" + msg + ")" : "")
                        : (msg != null && !msg.isBlank() ? msg : "Request Failure");
                errorCounts.put(errKey, errorCounts.getOrDefault(errKey, 0L) + 1);
            }
        }

        double avgLatency = totalCount == 0 ? 0.0 : (double) totalLatency / totalCount;
        Collections.sort(allResponseTimes);
        double median = getPercentile(allResponseTimes, 50.0);
        double p90 = getPercentile(allResponseTimes, 90.0);
        double p95 = getPercentile(allResponseTimes, 95.0);
        double p99 = getPercentile(allResponseTimes, 99.0);

        LiveMetricsCollector.LiveMetricsSnapshot snap = collector.getSnapshot();
        double overallTps = snap.overallTps;
        double errorPct = totalCount == 0 ? 0.0 : (double) totalFail * 100.0 / totalCount;
        double receivedKBps = snap.elapsedSeconds <= 0 ? 0.0 : (snap.totalBytes / 1024.0) / snap.elapsedSeconds;

        JMeterSummaryRow totalRow = new JMeterSummaryRow(
                "Total",
                totalCount,
                totalFail,
                errorPct,
                snap.avgLatency,
                minAll == Long.MAX_VALUE ? 0 : minAll,
                maxAll,
                median,
                p90,
                p95,
                p99,
                overallTps,
                receivedKBps,
                receivedKBps * 0.05, // approximate sent
                true
        );
        data.setTotalRow(totalRow);

        data.setTotalSamples(totalCount);
        data.setTotalFail(totalFail);
        data.setTotalPass(Math.max(0, totalCount - totalFail));
        data.setFailPct(errorPct);
        data.setPassPct(100.0 - errorPct);
        data.setOverallTps(overallTps);
        data.setAvgLatency(snap.avgLatency);
        data.setReceivedKBps(receivedKBps);
        data.setSentKBps(receivedKBps * 0.05);

        // Apdex
        long satisfied = 0;
        long tolerating = 0;
        for (Long rt : allResponseTimes) {
            if (rt <= data.getApdexT()) satisfied++;
            else if (rt <= data.getApdexF()) tolerating++;
        }
        long successfulSatisfied = Math.max(0, satisfied - totalFail);
        double apdex = totalCount == 0 ? 1.0 : (double) (successfulSatisfied + (tolerating / 2.0)) / totalCount;
        data.setApdexScore(Math.min(1.0, Math.max(0.0, apdex)));

        // Error Items
        for (Map.Entry<String, Long> entry : errorCounts.entrySet()) {
            double pctErrors = totalFail == 0 ? 0.0 : (double) entry.getValue() * 100.0 / totalFail;
            double pctAll = totalCount == 0 ? 0.0 : (double) entry.getValue() * 100.0 / totalCount;
            data.getErrorItems().add(new JMeterErrorItem(entry.getKey(), entry.getValue(), pctErrors, pctAll));
        }

        // Timeline Charts from Live Second Buckets
        Map<Long, LiveMetricsCollector.SecondBucket> buckets = collector.getSecondBuckets();
        if (!buckets.isEmpty()) {
            long minSec = buckets.keySet().stream().min(Long::compareTo).orElse(0L);

            // 1. Response Times Over Time
            JMeterChartSeries totalRtSeries = new JMeterChartSeries("Overall Average");
            Map<String, JMeterChartSeries> stepRtSeriesMap = new LinkedHashMap<>();
            for (StepSummaryStat s : summaries) {
                stepRtSeriesMap.put(s.getStepName(), new JMeterChartSeries(s.getStepName()));
            }

            // 2. Throughput / Total TPS
            JMeterChartSeries totalTps = new JMeterChartSeries("Total TPS");
            JMeterChartSeries successTps = new JMeterChartSeries("Transaction-success", "#10b981");
            JMeterChartSeries failTps = new JMeterChartSeries("Transaction-failure", "#ef4444");

            for (LiveMetricsCollector.SecondBucket b : buckets.values()) {
                long relSec = b.getSecondEpoch() - minSec;
                String timeStr = String.format("%02d:%02d", relSec / 60, relSec % 60);

                totalRtSeries.addPoint(relSec, b.getAvgLatency(), timeStr);
                totalTps.addPoint(relSec, b.getTotalRequests(), timeStr);
                successTps.addPoint(relSec, b.getSuccessCount(), timeStr);
                failTps.addPoint(relSec, b.getFailCount(), timeStr);

                for (Map.Entry<String, long[]> entry : b.getStepStats().entrySet()) {
                    JMeterChartSeries stepSeries = stepRtSeriesMap.get(entry.getKey());
                    if (stepSeries != null) {
                        double stepAvg = entry.getValue()[1] == 0 ? 0 : (double) entry.getValue()[0] / entry.getValue()[1];
                        stepSeries.addPoint(relSec, stepAvg, timeStr);
                    }
                }
            }

            data.getResponseTimesOverTimeSeries().add(totalRtSeries);
            for (JMeterChartSeries s : stepRtSeriesMap.values()) {
                if (!s.getPoints().isEmpty()) {
                    data.getResponseTimesOverTimeSeries().add(s);
                }
            }

            data.getTotalTpsSeries().add(totalTps);
            data.getTotalTpsSeries().add(successTps);
            data.getTotalTpsSeries().add(failTps);
        }

        // 3. Response Times: Percentiles
        List<Long> latencies = new ArrayList<>(collector.getAllLatencies());
        if (!latencies.isEmpty()) {
            Collections.sort(latencies);
            JMeterChartSeries pctSeries = new JMeterChartSeries("Overall");
            for (double p = 0.0; p <= 100.0; p += (p >= 90.0 ? 1.0 : 5.0)) {
                double val = getPercentile(latencies, p);
                pctSeries.addPoint(p, val, String.format("%.1f%%", p));
            }
            data.getResponseTimePercentilesSeries().add(pctSeries);

            for (StepSummaryStat s : summaries) {
                JMeterChartSeries stepPct = new JMeterChartSeries(s.getStepName());
                stepPct.addPoint(0.0, s.getMinResponseTime(), "0%");
                stepPct.addPoint(50.0, s.getMedian(), "50%");
                stepPct.addPoint(90.0, s.getP90(), "90%");
                stepPct.addPoint(95.0, s.getP95(), "95%");
                stepPct.addPoint(99.0, s.getP99(), "99%");
                stepPct.addPoint(100.0, s.getMaxResponseTime(), "100%");
                data.getResponseTimePercentilesSeries().add(stepPct);
            }
        }

        // 4. Response Times: Synthetic Distribution Overview
        long frustrated = 0;
        for (Long rt : allResponseTimes) {
            if (rt > data.getApdexF()) frustrated++;
        }
        double totalSamplesDbl = totalCount > 0 ? totalCount : 1.0;
        data.getResponseTimeDistribution().add(new JMeterDistributionItem(
                "Requests having response time <= " + data.getApdexT() + "ms",
                successfulSatisfied, (successfulSatisfied * 100.0 / totalSamplesDbl), "#10b981"));
        data.getResponseTimeDistribution().add(new JMeterDistributionItem(
                "Requests having response time > " + data.getApdexT() + "ms and <= " + data.getApdexF() + "ms",
                tolerating, (tolerating * 100.0 / totalSamplesDbl), "#eab308"));
        data.getResponseTimeDistribution().add(new JMeterDistributionItem(
                "Requests having response time > " + data.getApdexF() + "ms",
                frustrated, (frustrated * 100.0 / totalSamplesDbl), "#f97316"));
        data.getResponseTimeDistribution().add(new JMeterDistributionItem(
                "Requests in error",
                totalFail, (totalFail * 100.0 / totalSamplesDbl), "#ef4444"));

        return data;
    }

    private static double getPercentile(List<Long> sortedList, double percentile) {
        if (sortedList == null || sortedList.isEmpty()) return 0.0;
        int index = (int) Math.ceil((percentile / 100.0) * sortedList.size()) - 1;
        index = Math.max(0, Math.min(index, sortedList.size() - 1));
        return sortedList.get(index);
    }
}