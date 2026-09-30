package com.loadtest.jmeter;

import com.loadtest.metrics.LiveMetricsCollector;
import com.loadtest.metrics.SampleResultRecord;
import com.loadtest.model.*;
import org.apache.jmeter.assertions.DurationAssertion;
import org.apache.jmeter.assertions.ResponseAssertion;
import org.apache.jmeter.config.Arguments;
import org.apache.jmeter.config.Argument;
import org.apache.jmeter.config.CSVDataSet;
import org.apache.jmeter.control.LoopController;
import org.apache.jmeter.control.GenericController;
import org.apache.jmeter.engine.StandardJMeterEngine;
import org.apache.jmeter.extractor.JSR223PostProcessor;
import org.apache.jmeter.extractor.RegexExtractor;
import org.apache.jmeter.extractor.json.jsonpath.JSONPostProcessor;
import org.apache.jmeter.modifiers.CounterConfig;
import org.apache.jmeter.modifiers.JSR223PreProcessor;
import org.apache.jmeter.protocol.http.control.CookieManager;
import org.apache.jmeter.protocol.http.control.Header;
import org.apache.jmeter.protocol.http.control.HeaderManager;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerProxy;
import org.apache.jmeter.reporters.ResultCollector;
import org.apache.jmeter.samplers.SampleEvent;
import org.apache.jmeter.samplers.SampleListener;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jmeter.testelement.TestStateListener;
import org.apache.jmeter.threads.ThreadGroup;
import org.apache.jmeter.timers.ConstantTimer;
import org.apache.jmeter.util.JMeterUtils;
import org.apache.jorphan.collections.HashTree;
import org.apache.jorphan.collections.ListedHashTree;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileWriter;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public class JMeterEngineManager {
    private static final Logger log = LoggerFactory.getLogger(JMeterEngineManager.class);

    private static final AtomicBoolean initialized = new AtomicBoolean(false);
    private StandardJMeterEngine jmeterEngine;
    private Thread executionThread;
    private final AtomicBoolean isRunning = new AtomicBoolean(false);

    public interface ExecutionCallback {
        void onTestStarted();
        void onTestFinished(boolean wasCancelled);
        void onError(Throwable t);
    }

    public static synchronized void ensureInitialized() {
        if (initialized.get()) {
            return;
        }

        try {
            // Setup local jmeter-runtime home
            Path runtimeHome = Paths.get(System.getProperty("user.home"), ".echoload-jmeter");
            Path binDir = runtimeHome.resolve("bin");
            Files.createDirectories(binDir);

            Path propsFile = binDir.resolve("jmeter.properties");
            if (!Files.exists(propsFile)) {
                try (FileWriter writer = new FileWriter(propsFile.toFile())) {
                    writer.write("# Auto-generated JMeter Properties\n");
                    writer.write("jmeter.version=5.6.3\n");
                    writer.write("sampleresult.default.encoding=UTF-8\n");
                    writer.write("language=en\n");
                    writer.write("jmeterengine.stopfail.wait=2000\n");
                }
            }

            JMeterUtils.setJMeterHome(runtimeHome.toAbsolutePath().toString());
            JMeterUtils.loadJMeterProperties(propsFile.toAbsolutePath().toString());
            JMeterUtils.initLocale();
            initialized.set(true);
            log.info("Apache JMeter embedded engine initialized at {}", runtimeHome);
        } catch (Exception e) {
            log.error("Failed to initialize JMeter environment", e);
            throw new RuntimeException("Could not initialize embedded JMeter engine", e);
        }
    }

    public synchronized void runLoadTest(Project project,
                                        LiveMetricsCollector metricsCollector,
                                        ExecutionCallback callback) {
        if (isRunning.get()) {
            throw new IllegalStateException("A load test is already in progress");
        }

        ensureInitialized();
        metricsCollector.reset();

        executionThread = new Thread(() -> {
            isRunning.set(true);
            boolean cancelled = false;
            try {
                if (callback != null) {
                    callback.onTestStarted();
                }

                jmeterEngine = new StandardJMeterEngine();
                ListedHashTree testPlanTree = buildTestPlanTree(project, metricsCollector);

                jmeterEngine.configure(testPlanTree);
                jmeterEngine.runTest();

                // Wait until engine is done
                while (jmeterEngine.isActive()) {
                    Thread.sleep(200);
                }
            } catch (InterruptedException e) {
                cancelled = true;
                log.info("Load test thread was interrupted");
            } catch (Throwable t) {
                log.error("Error during load test execution", t);
                if (callback != null) {
                    callback.onError(t);
                }
                return;
            } finally {
                isRunning.set(false);
                if (callback != null) {
                    callback.onTestFinished(cancelled);
                }
            }
        }, "JMeter-Engine-Worker");

        executionThread.setDaemon(true);
        executionThread.start();
    }

    public synchronized void stopTest(boolean stopImmediately) {
        if (isRunning.get() && jmeterEngine != null) {
            log.info("Stopping load test, immediate={}", stopImmediately);
            jmeterEngine.stopTest(stopImmediately);
            if (executionThread != null && stopImmediately) {
                executionThread.interrupt();
            }
        }
    }

    public boolean isRunning() {
        return isRunning.get();
    }

    private ListedHashTree buildTestPlanTree(Project project, LiveMetricsCollector metricsCollector) {
        ListedHashTree rootTree = new ListedHashTree();

        // 1. TestPlan
        TestPlan testPlan = new TestPlan(project.getName());
        testPlan.setFunctionalMode(false);
        testPlan.setSerialized(false);
        Arguments environmentVariables = new Arguments();
        EnvironmentProfile activeEnvironment = getActiveEnvironment(project);
        if (activeEnvironment != null && activeEnvironment.getVariables() != null) {
            for (KeyValuePair variable : activeEnvironment.getVariables()) {
                if (variable.isEnabled() && variable.getKey() != null && !variable.getKey().trim().isEmpty()) {
                    environmentVariables.addArgument(new Argument(variable.getKey().trim(),
                            variable.getValue() == null ? "" : variable.getValue()));
                }
            }
        }
        testPlan.setUserDefinedVariables(environmentVariables);

        ListedHashTree testPlanTree = (ListedHashTree) rootTree.add(testPlan);

        // 2. Global Cookie Manager for session handling
        CookieManager cookieManager = new CookieManager();
        cookieManager.setName("HTTP Cookie Manager");
        cookieManager.setClearEachIteration(false);
        testPlanTree.add(cookieManager);

        // 3. Global Headers
        if (project.getGlobalHeaders() != null && !project.getGlobalHeaders().isEmpty()) {
            HeaderManager globalHeaderManager = new HeaderManager();
            globalHeaderManager.setName("Global Header Manager");
            for (KeyValuePair kv : project.getGlobalHeaders()) {
                if (kv.isEnabled() && kv.getKey() != null && !kv.getKey().trim().isEmpty()) {
                    globalHeaderManager.add(new Header(kv.getKey().trim(), kv.getValue() != null ? kv.getValue() : ""));
                }
            }
            testPlanTree.add(globalHeaderManager);
        }

        // 4. ThreadGroup (VUser Configuration)
        VUserConfig vuser = project.getVuserConfig();
        ThreadGroup threadGroup = new ThreadGroup();
        threadGroup.setName("VUser Pool (" + vuser.getThreadCount() + " Users)");
        threadGroup.setNumThreads(vuser.getThreadCount());
        threadGroup.setRampUp(vuser.getRampUpSeconds());

        LoopController loopController = new LoopController();
        if (vuser.isDurationBased()) {
            threadGroup.setScheduler(true);
            threadGroup.setDuration(vuser.getDurationSeconds());
            loopController.setLoops(-1);
            loopController.setContinueForever(true);
        } else {
            threadGroup.setScheduler(false);
            loopController.setLoops(vuser.getLoopCount());
        }
        loopController.initialize();
        threadGroup.setSamplerController(loopController);

        ListedHashTree threadGroupTree = (ListedHashTree) testPlanTree.add(threadGroup);

        // 5. CSV Data Set Config (VUser Data Import)
        if (vuser.isUseCsvData() && vuser.getCsvFilePath() != null && !vuser.getCsvFilePath().trim().isEmpty()) {
            CSVDataSet csvDataSet = new CSVDataSet();
            csvDataSet.setName("CSV Data Set (VUser Data)");
            csvDataSet.setProperty("filename", vuser.getCsvFilePath().trim());
            csvDataSet.setProperty("variableNames", vuser.getCsvVariableNames() != null ? vuser.getCsvVariableNames().trim() : "");
            csvDataSet.setProperty("delimiter", vuser.getCsvDelimiter());
            csvDataSet.setProperty("quotedData", false);
            csvDataSet.setProperty("recycle", vuser.isRecycleOnEOF());
            csvDataSet.setProperty("stopThread", vuser.isStopThreadOnEOF());
            csvDataSet.setProperty("shareMode", vuser.getSharingMode());
            csvDataSet.setProperty("ignoreFirstLine", true); // treat first line as header if variables not defined
            threadGroupTree.add(csvDataSet);
        }

        // 6. Real-time Live Listener
        Map<String, Long> stepMaxResponseTimes = new ConcurrentHashMap<>();
        LiveSampleListener liveListener = new LiveSampleListener(metricsCollector, vuser.getThreadCount(), stepMaxResponseTimes);
        threadGroupTree.add(liveListener);

        // 7. Test Modules and Test Cases (EchoAPI structure)
        for (TestModule module : project.getModules()) {
            if (!module.isEnabled()) continue;

            for (TestCase testCase : module.getTestCases()) {
                if (!testCase.isEnabled()) continue;

                for (TestStep step : testCase.getSteps()) {
                    if (!step.isEnabled()) continue;

                    addStepToTree(threadGroupTree,
                            activeEnvironment != null ? activeEnvironment.getBaseUrl() : project.getBaseUrl(),
                            activeEnvironment != null,
                            module.getName(), testCase.getName(), step,
                            stepMaxResponseTimes);
                }
            }
        }

        return rootTree;
    }

    private void addStepToTree(ListedHashTree parentTree, String defaultBaseUrl, boolean useEnvironmentBase,
                               String moduleName, String caseName, TestStep step,
                               Map<String, Long> stepMaxResponseTimes) {
        HttpRequestConfig req = step.getRequest();
        HTTPSamplerProxy sampler = new HTTPSamplerProxy();
        
        String stepFullName = "[" + moduleName + " > " + caseName + "] " + step.getName();
        // Keep each step isolated in its own controller so step-specific config
        // elements cannot leak into another request.
        GenericController stepController = new GenericController();
        stepController.setName(stepFullName);
        ListedHashTree stepTree = (ListedHashTree) parentTree.add(stepController);

        sampler.setName(stepFullName);

        // Keep legacy absolute step URLs when no environment profile is configured.
        // Once a profile is selected, its base URL intentionally replaces the origin.
        String targetUrl = useEnvironmentBase
                ? resolveUrl(req.getUrl(), defaultBaseUrl)
                : resolveRelativeUrl(req.getUrl(), defaultBaseUrl);

        try {
            URI uri = URI.create(targetUrl);
            sampler.setProtocol(uri.getScheme() != null ? uri.getScheme() : "https");
            sampler.setDomain(uri.getHost() != null ? uri.getHost() : "");
            if (uri.getPort() != -1) {
                sampler.setPort(uri.getPort());
            }
            String rawPath = uri.getRawPath() != null ? uri.getRawPath() : "/";
            if (uri.getRawQuery() != null) {
                rawPath += "?" + uri.getRawQuery();
            }
            sampler.setPath(rawPath);
        } catch (Exception e) {
            // fallback for dynamic variables like https://${host}/path
            sampler.setPath(targetUrl);
        }

        sampler.setMethod(req.getMethod().name());
        sampler.setFollowRedirects(true);
        sampler.setUseKeepAlive(true);
        sampler.setConnectTimeout(String.valueOf(req.getTimeoutMs()));
        sampler.setResponseTimeout(String.valueOf(req.getTimeoutMs()));

        // Query parameters
        if (req.getQueryParams() != null) {
            for (KeyValuePair param : req.getQueryParams()) {
                if (param.isEnabled() && param.getKey() != null && !param.getKey().trim().isEmpty()) {
                    sampler.addArgument(param.getKey().trim(), param.getValue() != null ? param.getValue() : "");
                }
            }
        }

        // Body Content
        if (req.getBodyType() != HttpRequestConfig.BodyType.NONE && req.getBody() != null && !req.getBody().isEmpty()) {
            sampler.setPostBodyRaw(true);
            sampler.addNonEncodedArgument("", req.getBody(), "");
        }

        // Step-specific headers must be inserted before the sampler. JMeter's
        // compiler processes ListedHashTree in order when collecting configs.
        if (req.getHeaders() != null && !req.getHeaders().isEmpty()) {
            HeaderManager stepHeaderManager = new HeaderManager();
            stepHeaderManager.setName(step.getName() + " Headers");
            Map<String, String> normalizedHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            for (KeyValuePair h : req.getHeaders()) {
                if (h.isEnabled() && h.getKey() != null && !h.getKey().trim().isEmpty()) {
                    normalizedHeaders.put(h.getKey().trim(), h.getValue() != null ? h.getValue() : "");
                }
            }
            normalizedHeaders.forEach((key, value) -> stepHeaderManager.add(new Header(key, value)));
            stepTree.add(stepHeaderManager);
        }

        ListedHashTree samplerTree = (ListedHashTree) stepTree.add(sampler);

        // The embedded engine can discard scoped HeaderManager instances while
        // compiling a programmatic tree. Apply the exact Step headers immediately
        // before sampling as well, including per-thread ${variable} resolution.
        if (req.getHeaders() != null && !req.getHeaders().isEmpty()) {
            JSR223PreProcessor headerPreProcessor = new JSR223PreProcessor();
            headerPreProcessor.setName(step.getName() + " Header PreProcessor");
            headerPreProcessor.setProperty("scriptLanguage", "groovy");
            headerPreProcessor.setProperty("script", buildHeaderPreProcessorScript(req.getHeaders()));
            samplerTree.add(headerPreProcessor);
        }

        // Variable Extractors (JSONPath / Regex) for chaining between steps
        if (step.getExtractors() != null) {
            for (VariableExtractor extractor : step.getExtractors()) {
                if (!extractor.isEnabled()) continue;

                if (extractor.getType() == VariableExtractor.Type.JSON_PATH) {
                    JSONPostProcessor jsonExtractor = new JSONPostProcessor();
                    jsonExtractor.setName("JSON Extractor: " + extractor.getVariableName());
                    jsonExtractor.setRefNames(extractor.getVariableName());
                    jsonExtractor.setJsonPathExpressions(extractor.getExpression());
                    jsonExtractor.setDefaultValues(extractor.getDefaultValue() != null ? extractor.getDefaultValue() : "");
                    jsonExtractor.setMatchNumbers("1");
                    samplerTree.add(jsonExtractor);
                } else if (extractor.getType() == VariableExtractor.Type.REGEX) {
                    RegexExtractor regexExtractor = new RegexExtractor();
                    regexExtractor.setName("Regex Extractor: " + extractor.getVariableName());
                    regexExtractor.setRefName(extractor.getVariableName());
                    regexExtractor.setRegex(extractor.getExpression());
                    regexExtractor.setTemplate("$1$");
                    regexExtractor.setMatchNumber(1);
                    regexExtractor.setDefaultValue(extractor.getDefaultValue() != null ? extractor.getDefaultValue() : "");
                    samplerTree.add(regexExtractor);
                }
            }
        }

        // Post-Response Script (e.g. token = res.data.token, pm.environment.set(...), vars.put(...))
        if (step.getPostScript() != null && !step.getPostScript().trim().isEmpty()) {
            JSR223PostProcessor postProcessor = new JSR223PostProcessor();
            postProcessor.setName("Post-Script: " + step.getName());
            postProcessor.setProperty("scriptLanguage", "groovy");
            postProcessor.setProperty("script", buildGroovyPostScript(step.getPostScript()));
            postProcessor.setProperty("cacheKey", "true");
            samplerTree.add(postProcessor);
        }

        // Assertions
        if (step.getAssertions() != null) {
            for (StepAssertion assertion : step.getAssertions()) {
                if (!assertion.isEnabled()) continue;

                if (assertion.getType() == StepAssertion.Type.STATUS_CODE) {
                    ResponseAssertion ra = new ResponseAssertion();
                    ra.setName("Status Code Assert: " + assertion.getExpectedValue());
                    ra.setTestFieldResponseCode();
                    ra.setToEqualsType();
                    ra.addTestString(assertion.getExpectedValue());
                    samplerTree.add(ra);
                } else if (assertion.getType() == StepAssertion.Type.RESPONSE_BODY_CONTAINS) {
                    ResponseAssertion ra = new ResponseAssertion();
                    ra.setName("Body Contains: " + assertion.getExpectedValue());
                    ra.setTestFieldResponseData();
                    ra.setToContainsType();
                    ra.addTestString(assertion.getExpectedValue());
                    samplerTree.add(ra);
                } else if (assertion.getType() == StepAssertion.Type.RESPONSE_TIME_LT) {
                    try {
                        long maxMs = Long.parseLong(assertion.getExpectedValue());
                        if (stepMaxResponseTimes != null) {
                            stepMaxResponseTimes.put(stepFullName, maxMs);
                        }
                    } catch (NumberFormatException ignored) {}
                }
            }
        }

        // Delay / Think time
        if (step.getDelayMs() > 0) {
            ConstantTimer timer = new ConstantTimer();
            timer.setName("Think Time (" + step.getDelayMs() + "ms)");
            timer.setDelay(String.valueOf(step.getDelayMs()));
            samplerTree.add(timer);
        }
    }

    private EnvironmentProfile getActiveEnvironment(Project project) {
        if (project.getEnvironments() != null && !project.getEnvironments().isEmpty()) {
            for (EnvironmentProfile profile : project.getEnvironments()) {
                if (profile.getName() != null && profile.getName().equals(project.getActiveEnvironment())) return profile;
            }
            return project.getEnvironments().get(0);
        }
        return null;
    }

    private String resolveRelativeUrl(String requestUrl, String baseUrl) {
        String request = requestUrl == null ? "" : requestUrl.trim();
        try {
            URI requestUri = URI.create(request);
            if (requestUri.isAbsolute()) return request;
        } catch (Exception ignored) {
            return request;
        }
        return resolveUrl(request, baseUrl);
    }

    private String resolveUrl(String requestUrl, String baseUrl) {
        String request = requestUrl == null ? "" : requestUrl.trim();
        String base = baseUrl == null ? "" : baseUrl.trim();
        if (base.isEmpty()) return request;
        try {
            URI baseUri = URI.create(base.endsWith("/") ? base.substring(0, base.length() - 1) : base);
            URI requestUri = URI.create(request);
            String path = requestUri.getRawPath() == null ? "/" : requestUri.getRawPath();
            String query = requestUri.getRawQuery();
            String combinedPath = (baseUri.getRawPath() == null ? "" : baseUri.getRawPath().replaceAll("/+$", ""))
                    + (path.startsWith("/") ? path : "/" + path);
            return new URI(baseUri.getScheme(), baseUri.getRawAuthority(), combinedPath,
                    query, null).toString();
        } catch (Exception ignored) {
            String prefix = base.replaceAll("/+$", "");
            return prefix + "/" + request.replaceAll("^/+", "");
        }
    }

    public static String buildGroovyPostScript(String userScript) {
        if (userScript == null || userScript.trim().isEmpty()) {
            return "";
        }

        // Convert JS variable declarations: "var x =", "let x =", "const x =" -> "x ="
        // so that Groovy assigns them to the Script binding and we can export them to JMeter vars
        String processedScript = userScript.replaceAll("(?m)^\\s*(let|var|const)\\s+([a-zA-Z0-9_$]+)\\s*=", "$2 =");

        return "import groovy.json.JsonSlurper\n" +
               "import groovy.json.JsonOutput\n\n" +
               "def responseBody = prev != null ? prev.getResponseDataAsString() : \"\"\n" +
               "def rawJson = null\n" +
               "try {\n" +
               "    if (responseBody != null && !responseBody.trim().isEmpty()) {\n" +
               "        rawJson = new JsonSlurper().parseText(responseBody)\n" +
               "    }\n" +
               "} catch (Exception ignored) {}\n\n" +
               "class SafeNavigator {\n" +
               "    private Object target\n" +
               "    SafeNavigator(Object target) { this.target = target }\n" +
               "    Object getProperty(String name) {\n" +
               "        if (target instanceof Map) {\n" +
               "            Map m = (Map) target\n" +
               "            if (m.containsKey(name)) {\n" +
               "                Object val = m.get(name)\n" +
               "                return (val instanceof Map || val instanceof List) ? new SafeNavigator(val) : val\n" +
               "            }\n" +
               "            if (name == 'data' || name == 'json' || name == 'body' || name == 'result') {\n" +
               "                return this\n" +
               "            }\n" +
               "            for (String sub : ['data', 'json', 'body', 'result']) {\n" +
               "                if (m.containsKey(sub) && m.get(sub) instanceof Map && ((Map) m.get(sub)).containsKey(name)) {\n" +
               "                    Object val = ((Map) m.get(sub)).get(name)\n" +
               "                    return (val instanceof Map || val instanceof List) ? new SafeNavigator(val) : val\n" +
               "                }\n" +
               "            }\n" +
               "        }\n" +
               "        return null\n" +
               "    }\n" +
               "    Object getAt(Object key) {\n" +
               "        if (target instanceof List && key instanceof Number) {\n" +
               "            int idx = ((Number) key).intValue()\n" +
               "            if (idx >= 0 && idx < ((List) target).size()) {\n" +
               "                Object item = ((List) target).get(idx)\n" +
               "                return (item instanceof Map || item instanceof List) ? new SafeNavigator(item) : item\n" +
               "            }\n" +
               "            return null\n" +
               "        }\n" +
               "        if (target instanceof Map) return getProperty(key.toString())\n" +
               "        return null\n" +
               "    }\n" +
               "    String toString() { return target != null ? target.toString() : \"\" }\n" +
               "    Object asType(Class clazz) {\n" +
               "        if (clazz == String) return toString()\n" +
               "        return target != null ? target.asType(clazz) : null\n" +
               "    }\n" +
               "}\n\n" +
               "def res = rawJson != null ? new SafeNavigator(rawJson) : new SafeNavigator([:])\n" +
               "def data = res\n\n" +
               "def pm = [\n" +
               "    response: [\n" +
               "        json: { -> rawJson },\n" +
               "        text: { -> responseBody },\n" +
               "        code: prev != null ? prev.getResponseCode() : \"200\"\n" +
               "    ],\n" +
               "    environment: [\n" +
               "        set: { String k, Object v -> vars.put(k, v != null ? v.toString() : \"\") },\n" +
               "        get: { String k -> vars.get(k) }\n" +
               "    ],\n" +
               "    variables: [\n" +
               "        set: { String k, Object v -> vars.put(k, v != null ? v.toString() : \"\") },\n" +
               "        get: { String k -> vars.get(k) }\n" +
               "    ]\n" +
               "]\n\n" +
               "def JSON = [\n" +
               "    parse: { String s -> new JsonSlurper().parseText(s) },\n" +
               "    stringify: { Object o -> JsonOutput.toJson(o) }\n" +
               "]\n\n" +
               "def initialKeys = new HashSet(binding.variables.keySet())\n\n" +
               "try {\n" +
               processedScript + "\n" +
               "} catch (Throwable t) {\n" +
               "    log.error(\"Post-Script error: \" + t.getMessage(), t)\n" +
               "}\n\n" +
               "binding.variables.each { k, v ->\n" +
               "    if (!initialKeys.contains(k) && k != 'res' && k != 'data' && k != 'rawJson' && k != 'responseBody' && k != 'pm' && k != 'JSON' && k != 'initialKeys') {\n" +
               "        vars.put(k.toString(), v != null ? v.toString() : \"\")\n" +
               "    }\n" +
               "}\n";
    }

    static String buildHeaderPreProcessorScript(java.util.List<KeyValuePair> headers) {
        Map<String, String> normalized = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (KeyValuePair header : headers) {
            if (header.isEnabled() && header.getKey() != null && !header.getKey().trim().isEmpty()) {
                normalized.put(header.getKey().trim(), header.getValue() != null ? header.getValue() : "");
            }
        }

        StringBuilder script = new StringBuilder();
        script.append("import org.apache.jmeter.protocol.http.control.Header\n")
                .append("import org.apache.jmeter.protocol.http.control.HeaderManager\n")
                .append("def resolveValue = { String value ->\n")
                .append("    value.replaceAll(/\\$\\{([^}]+)\\}/) { all, name -> vars.get(name) ?: all }\n")
                .append("}\n")
                .append("def manager = new HeaderManager()\n");
        normalized.forEach((key, value) -> script.append("manager.add(new Header(")
                .append(groovyString(key)).append(", resolveValue(")
                .append(groovyString(value)).append(")))\n"));
        script.append("sampler.setHeaderManager(manager)\n");
        return script.toString();
    }

    private static String groovyString(String value) {
        return "'" + value.replace("\\", "\\\\")
                .replace("'", "\\'")
                .replace("\r", "\\r")
                .replace("\n", "\\n") + "'";
    }

    /**
     * Custom JMeter Listener that streams live metrics to LiveMetricsCollector
     */
    public static class LiveSampleListener extends ResultCollector implements SampleListener, TestStateListener {
        private final LiveMetricsCollector collector;
        private final int totalConfiguredThreads;
        private final Map<String, Long> stepMaxResponseTimes;

        public LiveSampleListener(LiveMetricsCollector collector, int totalConfiguredThreads) {
            this(collector, totalConfiguredThreads, Collections.emptyMap());
        }

        public LiveSampleListener(LiveMetricsCollector collector, int totalConfiguredThreads, Map<String, Long> stepMaxResponseTimes) {
            this.collector = collector;
            this.totalConfiguredThreads = totalConfiguredThreads;
            this.stepMaxResponseTimes = stepMaxResponseTimes != null ? stepMaxResponseTimes : Collections.emptyMap();
        }

        @Override
        public void sampleOccurred(SampleEvent event) {
            SampleResult result = event.getResult();
            if (result == null) return;

            collector.updateActiveThreads(result.getAllThreads());

            String method = "HTTP";
            if (result instanceof org.apache.jmeter.protocol.http.sampler.HTTPSampleResult httpResult) {
                method = httpResult.getHTTPMethod() != null ? httpResult.getHTTPMethod() : "HTTP";
            }

            String responseCode = result.getResponseCode() != null ? result.getResponseCode() : "0";
            boolean isHttp200Ok = "200".equals(responseCode) || (responseCode.startsWith("2") && responseCode.length() == 3);

            boolean success = result.isSuccessful();
            if (isHttp200Ok && !success) {
                // If HTTP returned 200 OK (or 2xx), treat status as PASS unless a non-duration assertion failed
                boolean hasNonDurationFailure = false;
                org.apache.jmeter.assertions.AssertionResult[] assertions = result.getAssertionResults();
                if (assertions != null) {
                    for (org.apache.jmeter.assertions.AssertionResult ar : assertions) {
                        if (ar.isFailure() || ar.isError()) {
                            String name = ar.getName() != null ? ar.getName().toLowerCase() : "";
                            String msg = ar.getFailureMessage() != null ? ar.getFailureMessage().toLowerCase() : "";
                            if (!name.contains("duration") && !name.contains("response time")
                                    && !msg.contains("lasted too long") && !msg.contains("duration")) {
                                hasNonDurationFailure = true;
                                break;
                            }
                        }
                    }
                }
                if (!hasNonDurationFailure) {
                    success = true;
                }
            }

            // Check response time status against threshold (default 3000ms or step's configured threshold)
            long threshold = stepMaxResponseTimes.getOrDefault(result.getSampleLabel(), 3000L);
            boolean isResTimePass = result.getTime() <= threshold;
            String resTimeStatus = isResTimePass ? "PASS" : "FAIL (> " + threshold + "ms)";

            String message = result.getResponseMessage() != null ? result.getResponseMessage() : "";
            if (!success) {
                org.apache.jmeter.assertions.AssertionResult[] assertions = result.getAssertionResults();
                if (assertions != null && assertions.length > 0) {
                    for (org.apache.jmeter.assertions.AssertionResult ar : assertions) {
                        if (ar.isFailure() || ar.isError()) {
                            String failMsg = ar.getFailureMessage();
                            if (failMsg != null && !failMsg.trim().isEmpty()) {
                                message = failMsg.trim();
                                break;
                            } else if (ar.getName() != null && !ar.getName().trim().isEmpty()) {
                                message = "Assertion failed: " + ar.getName().trim();
                                break;
                            }
                        }
                    }
                }
            } else if (message.isEmpty() || message.equalsIgnoreCase("OK")) {
                message = "OK";
            }

            SampleResultRecord record = new SampleResultRecord(
                    result.getTimeStamp(),
                    result.getSampleLabel(),
                    method,
                    result.getUrlAsString() != null ? result.getUrlAsString() : "",
                    responseCode,
                    success,
                    result.getTime(),
                    result.getBytesAsLong(),
                    message,
                    result.getThreadName() != null ? result.getThreadName() : "",
                    result.getRequestHeaders(),
                    result.getSamplerData(),
                    result.getResponseHeaders(),
                    result.getResponseDataAsString(),
                    resTimeStatus
            );

            collector.addSample(record);
        }

        @Override
        public void sampleStarted(SampleEvent e) {}

        @Override
        public void sampleStopped(SampleEvent e) {}

        @Override
        public void testStarted() {}

        @Override
        public void testStarted(String host) {}

        @Override
        public void testEnded() {
            collector.updateActiveThreads(0);
        }

        @Override
        public void testEnded(String host) {
            collector.updateActiveThreads(0);
        }
    }
}
