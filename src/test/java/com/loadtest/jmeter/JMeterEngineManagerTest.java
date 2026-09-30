package com.loadtest.jmeter;

import com.loadtest.metrics.LiveMetricsCollector;
import com.loadtest.model.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class JMeterEngineManagerTest {

    @Test
    public void runLoadTestUsesStepHeadersAndJsonBody() throws Exception {
        AtomicReference<String> receivedContentType = new AtomicReference<>();
        AtomicReference<String> receivedMarker = new AtomicReference<>();
        AtomicReference<String> receivedBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/login", exchange -> {
            receivedContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            receivedMarker.set(exchange.getRequestHeaders().getFirst("X-Step-Header"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();

        try {
            Project project = new Project();
            project.setName("Header integration test");
            TestModule module = new TestModule("Module", "");
            TestCase testCase = new TestCase("Case", "");
            TestStep step = new TestStep("POST JSON", HttpMethod.POST,
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/login");
            step.getRequest().setBodyType(HttpRequestConfig.BodyType.JSON);
            step.getRequest().setBody("{\"emp_id\":\"86604076\"}");
            step.getRequest().getHeaders().add(new KeyValuePair("Content-Type", "application/json"));
            step.getRequest().getHeaders().add(new KeyValuePair("X-Step-Header", "editor-value"));
            testCase.getSteps().add(step);
            module.getTestCases().add(testCase);
            project.getModules().add(module);
            project.getVuserConfig().setThreadCount(1);
            project.getVuserConfig().setRampUpSeconds(0);
            project.getVuserConfig().setLoopCount(1);
            project.getVuserConfig().setUseCsvData(false);

            CountDownLatch finished = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            new JMeterEngineManager().runLoadTest(project, new LiveMetricsCollector(),
                    new JMeterEngineManager.ExecutionCallback() {
                        @Override public void onTestStarted() { }
                        @Override public void onTestFinished(boolean wasCancelled) { finished.countDown(); }
                        @Override public void onError(Throwable t) { failure.set(t); finished.countDown(); }
                    });

            Assertions.assertTrue(finished.await(20, TimeUnit.SECONDS));
            Assertions.assertNull(failure.get());
            Assertions.assertEquals("application/json", receivedContentType.get());
            Assertions.assertEquals("editor-value", receivedMarker.get());
            Assertions.assertEquals("{\"emp_id\":\"86604076\"}", receivedBody.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    public void testJMeterExecutionWithCsv() throws Exception {
        Project project = new Project();
        project.setName("Integration Test Plan");
        project.setBaseUrl("https://httpbin.org");

        // Module
        TestModule module = new TestModule("Test Module", "Sample module");
        TestCase testCase = new TestCase("Test Case 1", "Sample case");

        TestStep step = new TestStep("GET /get", HttpMethod.GET, "https://httpbin.org/get?user=${username}");
        step.getAssertions().add(new StepAssertion(StepAssertion.Type.STATUS_CODE, "200"));
        testCase.getSteps().add(step);
        module.getTestCases().add(testCase);
        project.getModules().add(module);

        // VUser & CSV
        File csvFile = new File("sample_vusers.csv");
        VUserConfig vuser = project.getVuserConfig();
        vuser.setThreadCount(2);
        vuser.setRampUpSeconds(1);
        vuser.setLoopCount(1);
        vuser.setUseCsvData(true);
        vuser.setCsvFilePath(csvFile.getAbsolutePath());
        vuser.setCsvVariableNames("username,password,role,userId");

        JMeterEngineManager manager = new JMeterEngineManager();
        LiveMetricsCollector collector = new LiveMetricsCollector();

        CountDownLatch latch = new CountDownLatch(1);
        manager.runLoadTest(project, collector, new JMeterEngineManager.ExecutionCallback() {
            @Override
            public void onTestStarted() {
            }

            @Override
            public void onTestFinished(boolean wasCancelled) {
                latch.countDown();
            }

            @Override
            public void onError(Throwable t) {
                t.printStackTrace();
                latch.countDown();
            }
        });

        boolean finished = latch.await(30, TimeUnit.SECONDS);
        Assertions.assertTrue(finished, "Load test should finish within 30 seconds");

        LiveMetricsCollector.LiveMetricsSnapshot snap = collector.getSnapshot();
        Assertions.assertTrue(snap.totalRequests >= 2, "Expected at least 2 requests (2 threads x 1 loop)");
        Assertions.assertEquals(1, collector.getStepSummaries().size(), "Expected 1 step summary");
    }

    @Test
    public void testSaveService() {
        try {
            JMeterEngineManager manager = new JMeterEngineManager();
            Project project = Project.createDefaultSample();
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            manager.exportToJmx(project, baos);
            String xml = baos.toString(StandardCharsets.UTF_8);
            System.out.println("=== Generated JMX length: " + xml.length() + " ===");
            System.out.println("XML CONTENT:\n" + xml);
            Assertions.assertTrue(xml.contains("TestPlan") || xml.contains("jmeterTestPlan") || xml.contains("hashTree"));

            // Test ZIP export
            File tempZip = File.createTempFile("jmeter_bundle_", ".zip");
            tempZip.deleteOnExit();
            manager.exportProjectToZip(project, tempZip);
            Assertions.assertTrue(tempZip.exists() && tempZip.length() > 0);

            // Verify zip contains jmx, bat, sh, readme, json
            boolean hasJmx = false, hasBat = false, hasSh = false, hasReadme = false, hasJson = false;
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(tempZip)) {
                var entries = zf.entries();
                while (entries.hasMoreElements()) {
                    var entry = entries.nextElement();
                    if (entry.getName().endsWith(".jmx")) hasJmx = true;
                    if ("run.bat".equals(entry.getName())) hasBat = true;
                    if ("run.sh".equals(entry.getName())) hasSh = true;
                    if ("README.md".equals(entry.getName())) hasReadme = true;
                    if (entry.getName().endsWith(".json")) hasJson = true;
                }
            }
            Assertions.assertTrue(hasJmx, "ZIP must contain .jmx");
            Assertions.assertTrue(hasBat, "ZIP must contain run.bat");
            Assertions.assertTrue(hasSh, "ZIP must contain run.sh");
            Assertions.assertTrue(hasReadme, "ZIP must contain README.md");
            Assertions.assertTrue(hasJson, "ZIP must contain project .json");
        } catch (Throwable t) {
            t.printStackTrace();
            Assertions.fail(t);
        }
    }

    @Test
    public void testPathVariablesResolvedInJmxExport() throws Exception {
        Project project = new Project();
        project.setName("Path Variable Project");
        project.setBaseUrl("http://localhost:3333");

        TestModule module = new TestModule("Chat Module", "");
        TestCase testCase = new TestCase("Chat Case", "");
        TestStep step = new TestStep("Unread Count", HttpMethod.GET,
                "/api/chat/chats/:employee_id/unread-count/{type}");
        step.getRequest().getPathVariables().add(new KeyValuePair(true, "employee_id", "{{employee_token}}"));
        step.getRequest().getPathVariables().add(new KeyValuePair(true, "type", "sp"));
        testCase.getSteps().add(step);
        module.getTestCases().add(testCase);
        project.getModules().add(module);

        JMeterEngineManager manager = new JMeterEngineManager();
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        manager.exportToJmx(project, baos);
        String xml = baos.toString(StandardCharsets.UTF_8);

        Assertions.assertTrue(xml.contains("/api/chat/chats/${employee_token}/unread-count/sp"),
                "Generated JMX should have path variables resolved to ${employee_token} and sp");
    }


    @Test
    public void runLoadTestSubstitutesPathVariables() throws Exception {
        AtomicReference<String> receivedPath = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat/chats/", exchange -> {
            receivedPath.set(exchange.getRequestURI().getPath());
            byte[] response = "{\"unread\":0}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();

        try {
            Project project = new Project();
            project.setName("Path Var Test");
            EnvironmentProfile env = new EnvironmentProfile("Local", "http://127.0.0.1:" + server.getAddress().getPort());
            env.getVariables().add(new KeyValuePair(true, "employee_id", "\"86427462\""));
            project.getEnvironments().add(env);
            project.setActiveEnvironment(env.getName());

            TestModule module = new TestModule("Module", "");
            TestCase testCase = new TestCase("Case", "");
            TestStep step = new TestStep("Unread Count", HttpMethod.GET,
                    "/api/chat/chats/:employee_id/unread-count/sp");
            step.getRequest().getPathVariables().add(new KeyValuePair(true, "employee_id", "${employee_id}"));
            testCase.getSteps().add(step);
            module.getTestCases().add(testCase);
            project.getModules().add(module);
            project.getVuserConfig().setThreadCount(1);
            project.getVuserConfig().setRampUpSeconds(0);
            project.getVuserConfig().setLoopCount(1);
            project.getVuserConfig().setUseCsvData(false);

            CountDownLatch finished = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            new JMeterEngineManager().runLoadTest(project, new LiveMetricsCollector(),
                    new JMeterEngineManager.ExecutionCallback() {
                        @Override public void onTestStarted() { }
                        @Override public void onTestFinished(boolean wasCancelled) { finished.countDown(); }
                        @Override public void onError(Throwable t) { failure.set(t); finished.countDown(); }
                    });

            Assertions.assertTrue(finished.await(20, TimeUnit.SECONDS));
            Assertions.assertNull(failure.get());
            Assertions.assertEquals("/api/chat/chats/86427462/unread-count/sp", receivedPath.get());
        } finally {
            server.stop(0);
        }
    }

}
