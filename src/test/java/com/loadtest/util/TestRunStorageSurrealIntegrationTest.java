package com.loadtest.util;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loadtest.jmeter.JMeterEngineManager;
import com.loadtest.metrics.JMeterReportParser;
import com.loadtest.metrics.LiveMetricsCollector;
import com.loadtest.metrics.SampleResultRecord;
import com.loadtest.model.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import java.io.File;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

/** Real persistent SurrealDB; opt in after running install-surrealdb.ps1. No user history is touched. */
@EnabledIfEnvironmentVariable(named = "ECHOLOAD_SURREAL_INTEGRATION", matches = "true")
class TestRunStorageSurrealIntegrationTest {
    private static final String REQUEST_HEADERS = "Connection: keep-alive\nAuthorization: Bearer fixture-token\nX-Request: value";
    @TempDir static Path temporary;
    private static Process server;
    private static int port;
    private static String endpoint;
    private static final Map<String, String> previous = new HashMap<>();

    @BeforeAll static void prepare() throws Exception {
        try (ServerSocket socket = new ServerSocket(0)) { port = socket.getLocalPort(); }
        endpoint = "http://127.0.0.1:" + port;
        property("echoload.surreal.endpoint", endpoint);
        property("echoload.surreal.namespace", "echoload_integration");
        property("echoload.surreal.database", "history");
        property("echoload.surreal.autoStart", "false");
        property("echoload.surreal.autoProvision", "true");
        property("echoload.surreal.user", "");
        property("echoload.surreal.token", "");
        property("echoload.history.directory", temporary.resolve("spool").toString());
        startServer();
    }

    private static void property(String key, String value) {
        previous.put(key, System.getProperty(key));
        System.setProperty(key, value);
    }

    private static void startServer() throws Exception {
        Path binary = Path.of(System.getProperty("user.home"), ".echoload", "tools", "surreal.exe");
        assertTrue(Files.isRegularFile(binary), "Run install-surrealdb.ps1 before integration tests");
        ProcessBuilder builder = new ProcessBuilder(binary.toString(), "start", "--bind", "127.0.0.1:" + port,
                "--unauthenticated", "--log", "error", "surrealkv://" + temporary.resolve("database").toString().replace('\\', '/'));
        builder.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(temporary.resolve("server.log").toFile()));
        server = builder.start();
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (System.nanoTime() < deadline) {
            try {
                if (client.send(HttpRequest.newBuilder(URI.create(endpoint + "/health")).timeout(Duration.ofSeconds(1)).build(),
                        HttpResponse.BodyHandlers.discarding()).statusCode() == 200) return;
            } catch (Exception ignored) { }
            Thread.sleep(100);
        }
        fail("SurrealDB failed to start: " + Files.readString(temporary.resolve("server.log")));
    }

    private static void stopServer() throws Exception {
        if (server != null && server.isAlive()) {
            server.destroy();
            if (!server.waitFor(5, TimeUnit.SECONDS)) server.destroyForcibly().waitFor();
        }
    }

    @AfterAll static void cleanUp() throws Exception {
        stopServer();
        previous.forEach((key, value) -> { if (value == null) System.clearProperty(key); else System.setProperty(key, value); });
    }

    private record Fixture(TestRunStorage.Run run, LiveMetricsCollector collector, Path spool) { }

    private Fixture fixture(int count) throws Exception {
        LiveMetricsCollector collector = new LiveMetricsCollector();
        collector.reset(); collector.updateActiveThreads(3);
        TestRunStorage.RecordLog log = TestRunStorage.startRecordLog();
        collector.addRecordListener(log::append);
        long started = System.currentTimeMillis();
        for (int i = 0; i < count; i++) {
            collector.addSample(new SampleResultRecord(started + i, "step", "GET", "http://localhost/sample?i=" + i,
                    i % 10 == 0 ? "500" : "200", i % 10 != 0, 50 + i % 100, 1234,
                    "sample " + i, "VU-1", REQUEST_HEADERS, "request 'quoted' ไทย", "Content-Type: application/json",
                    "{\"index\":" + i + ",\"text\":\"response 'quoted' ไทย\"}", "PASS"));
        }
        log.close(); collector.finish();
        TestRunStorage.Run run = new TestRunStorage.Run();
        run.startedAt = started; run.finishedAt = started + Math.max(count, 1);
        run.projectName = "DB lifecycle " + UUID.randomUUID(); run.status = "FINISHED";
        run.configuration = new VUserConfig(); run.configuration.setThreadCount(3);
        run.report = JMeterReportParser.fromLiveCollector(collector, Map.of());
        run.recordLog = log.name;
        TestRunStorage.captureMonitor(run, collector);
        return new Fixture(run, collector, TestRunStorage.directory().resolve(log.name));
    }

    @Test void savesThenClearsAndReloadsPagedDetailsAfterDatabaseRestart() throws Exception {
        Fixture fixture = fixture(1007);
        assertEquals(500, fixture.collector.getRecentRecords().size());
        File handle = TestRunStorage.save(fixture.run);
        assertFalse(handle.exists(), "DB handles must not be local report files");
        assertFalse(Files.exists(fixture.spool), "Delete spool only after committed save");
        fixture.collector.releaseRunData();
        fixture.run.report = null; fixture.run.endpoints.clear(); fixture.run.monitorPoints.clear();
        assertTrue(fixture.collector.getRecentRecords().isEmpty());
        assertTrue(fixture.collector.getStepSummaries().isEmpty());
        stopServer(); startServer();
        TestRunStorage.Run loaded = TestRunStorage.load(handle);
        assertEquals(1007, loaded.report.getTotalSamples());
        assertEquals(101, loaded.report.getTotalFail());
        assertEquals(1007, loaded.storedRequestCount);
        assertEquals(1007L * 1234, loaded.totalBytes);
        assertFalse(loaded.endpoints.isEmpty()); assertFalse(loaded.monitorPoints.isEmpty());
        assertFalse(loaded.report.getResponseTimesOverTimeSeries().isEmpty());
        var first = TestRunStorage.readRecordPage(loaded, 0, 500);
        var second = TestRunStorage.readRecordPage(loaded, 1, 500);
        var third = TestRunStorage.readRecordPage(loaded, 2, 500);
        assertEquals(500, first.size()); assertEquals(500, second.size()); assertEquals(7, third.size());
        assertTrue(TestRunStorage.readRecordPage(loaded, 3, 500).isEmpty());
        assertTrue(first.get(0).getUrl().endsWith("i=0")); assertTrue(second.get(0).getUrl().endsWith("i=500"));
        assertTrue(third.get(6).getResponseBody().contains("\"index\":1006"));
        assertEquals("request 'quoted' ไทย", first.get(0).getRequestBody());
        assertEquals(REQUEST_HEADERS, first.get(0).getRequestHeaders());
        assertEquals("Content-Type: application/json", first.get(0).getResponseHeaders());
        assertTrue(first.get(0).getResponseBody().contains("response 'quoted' ไทย"));
        assertTrue(TestRunStorage.listEntries(0, 100, false).stream().anyMatch(e -> e.file.equals(handle) && e.requests == 1007));
    }

    @Test void unavailableDatabaseRetainsResultsAndSpoolForRetry() throws Exception {
        Fixture fixture = fixture(203);
        stopServer();
        assertThrows(Exception.class, () -> TestRunStorage.save(fixture.run));
        assertNotNull(fixture.run.report); assertTrue(Files.exists(fixture.spool));
        assertEquals(203, fixture.collector.getTotalRequests());
        String originalId = fixture.run.storageId;
        startServer();
        File handle = TestRunStorage.save(fixture.run);
        assertEquals(originalId, fixture.run.storageId);
        assertFalse(Files.exists(fixture.spool));
        assertEquals(203, TestRunStorage.load(handle).storedRequestCount);
    }

    @Test void repeatedLegacyImportIsIdempotentAndPreservesOriginalFiles() throws Exception {
        Fixture fixture = fixture(111);
        File legacy = TestRunStorage.directory().resolve("legacy.json").toFile();
        new ObjectMapper().setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
                .setVisibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY).writeValue(legacy, fixture.run);
        File first = TestRunStorage.importLegacy(legacy);
        File second = TestRunStorage.importLegacy(legacy);
        assertEquals(first, second); assertTrue(legacy.exists()); assertTrue(Files.exists(fixture.spool));
        assertEquals(111, TestRunStorage.load(first).storedRequestCount);
        assertEquals(111, TestRunStorage.readRecordPage(TestRunStorage.load(first), 0, 500).size());
        assertEquals(1, TestRunStorage.listEntries(0, 100, true).size());
        assertThrows(IllegalArgumentException.class, () -> TestRunStorage.readRecordPage(fixture.run, -1, 500));
    }

    @Test void completedJmeterRunIsStoredAndReopenedWithoutCollectorData() throws Exception {
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/sample", exchange -> {
            byte[] bytes = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes); exchange.close();
        });
        http.start();
        TestRunStorage.RecordLog log = TestRunStorage.startRecordLog();
        try {
            Project project = new Project();
            TestModule module = new TestModule("Module", "");
            TestCase testCase = new TestCase("Case", "");
            testCase.getSteps().add(new TestStep("GET", HttpMethod.GET, "http://127.0.0.1:" + http.getAddress().getPort() + "/sample"));
            module.getTestCases().add(testCase); project.getModules().add(module);
            project.getVuserConfig().setThreadCount(1); project.getVuserConfig().setRampUpSeconds(0);
            project.getVuserConfig().setLoopCount(8); project.getVuserConfig().setUseCsvData(false);
            LiveMetricsCollector collector = new LiveMetricsCollector(); collector.addRecordListener(log::append);
            CountDownLatch finished = new CountDownLatch(1); AtomicReference<Throwable> failure = new AtomicReference<>();
            new JMeterEngineManager().runLoadTest(project, collector, new JMeterEngineManager.ExecutionCallback() {
                public void onTestStarted() { }
                public void onTestFinished(boolean cancelled) { finished.countDown(); }
                public void onError(Throwable error) { failure.set(error); }
            });
            assertTrue(finished.await(30, TimeUnit.SECONDS)); assertNull(failure.get());
            log.close();
            assertEquals(8, collector.getTotalRequests());
            TestRunStorage.Run run = new TestRunStorage.Run();
            run.startedAt = System.currentTimeMillis() - 1000; run.finishedAt = System.currentTimeMillis();
            run.status = "FINISHED"; run.projectName = "Actual JMeter HTTP"; run.configuration = project.getVuserConfig();
            run.recordLog = log.name; run.report = JMeterReportParser.fromLiveCollector(collector, Map.of());
            TestRunStorage.captureMonitor(run, collector);
            File handle = TestRunStorage.save(run); collector.releaseRunData(); run.report = null;
            TestRunStorage.Run loaded = TestRunStorage.load(handle);
            assertEquals(8, loaded.report.getTotalSamples()); assertEquals(0, loaded.report.getTotalFail());
            assertEquals("{\"ok\":true}", TestRunStorage.readRecordPage(loaded, 0, 500).get(0).getResponseBody());
        } finally { try { log.close(); } catch (Exception ignored) { } http.stop(0); }
    }
}
