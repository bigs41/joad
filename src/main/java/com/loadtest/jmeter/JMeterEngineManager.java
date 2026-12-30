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
import org.apache.jmeter.control.IfController;
import org.apache.jmeter.engine.StandardJMeterEngine;
import org.apache.jmeter.extractor.JSR223PostProcessor;
import org.apache.jmeter.extractor.RegexExtractor;
import org.apache.jmeter.extractor.json.jsonpath.JSONPostProcessor;
import org.apache.jmeter.modifiers.CounterConfig;
import org.apache.jmeter.modifiers.JSR223PreProcessor;
import org.apache.jmeter.processor.PreProcessor;
import org.apache.jmeter.protocol.http.control.CookieManager;
import org.apache.jmeter.protocol.http.control.Header;
import org.apache.jmeter.protocol.http.control.HeaderManager;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerBase;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerProxy;
import org.apache.jmeter.reporters.ResultCollector;
import org.apache.jmeter.samplers.SampleEvent;
import org.apache.jmeter.samplers.SampleListener;
import org.apache.jmeter.samplers.SampleResult;
import org.apache.jmeter.testelement.AbstractTestElement;
import org.apache.jmeter.testelement.TestPlan;
import org.apache.jmeter.testelement.TestStateListener;
import org.apache.jmeter.save.SaveService;
import org.apache.jmeter.threads.ThreadGroup;
import org.apache.jmeter.timers.ConstantTimer;
import org.apache.jmeter.util.JMeterUtils;
import org.apache.jorphan.collections.HashTree;
import org.apache.jorphan.collections.ListedHashTree;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class JMeterEngineManager {
    private static final Logger log = LoggerFactory.getLogger(JMeterEngineManager.class);

    private static final AtomicBoolean initialized = new AtomicBoolean(false);
    private volatile StandardJMeterEngine jmeterEngine;
    private volatile Thread executionThread;
    private final AtomicBoolean isRunning = new AtomicBoolean(false);
    private final AtomicBoolean stopRequested = new AtomicBoolean(false);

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
            try {
                SaveService.loadProperties();
            } catch (Throwable t) {
                log.warn("Could not load SaveService properties: {}", t.getMessage());
            }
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

        metricsCollector.reset();
        stopRequested.set(false);
        isRunning.set(true);

        executionThread = new Thread(() -> {
            boolean cancelled = false;
            try {
                ensureInitialized();
                if (callback != null) {
                    callback.onTestStarted();
                }

                jmeterEngine = new StandardJMeterEngine();
                ListedHashTree testPlanTree = buildTestPlanTree(project, metricsCollector);

                jmeterEngine.configure(testPlanTree);
                jmeterEngine.runTest();
                if (stopRequested.get()) jmeterEngine.stopTest(false);
                // Wait for the engine future, including teardown; propagate asynchronous failures.
                while (true) {
                    try {
                        jmeterEngine.awaitTermination(Duration.ofSeconds(1));
                        break;
                    } catch (TimeoutException ignored) { }
                }
            } catch (InterruptedException e) {
                cancelled = true;
                log.info("Load test thread was interrupted");
                // Do not archive/clear metrics until JMeter has really stopped emitting samples.
                if (jmeterEngine != null) {
                    stopAndAwaitEngine();
                }
            } catch (Throwable t) {
                log.error("Error during load test execution", t);
                if (jmeterEngine != null && jmeterEngine.isActive()) {
                    stopAndAwaitEngine();
                }
                if (callback != null) {
                    callback.onError(t);
                }
                return;
            } finally {
                metricsCollector.finish();
                // JMeter 5.6.3 keeps a static singleton even after normal completion.
                // Replace it with an unconfigured engine so the old test tree can be collected.
                if (jmeterEngine != null) new StandardJMeterEngine();
                jmeterEngine = null;
                executionThread = null;
                try {
                    if (callback != null) callback.onTestFinished(cancelled || stopRequested.get());
                } finally {
                    isRunning.set(false);
                }
            }
        }, "JMeter-Engine-Worker");

        executionThread.setDaemon(true);
        executionThread.start();
    }

    public synchronized void stopTest(boolean stopImmediately) {
        if (isRunning.get()) stopRequested.set(true);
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

    private void stopAndAwaitEngine() {
        jmeterEngine.stopTest(true);
        while (true) {
            try {
                jmeterEngine.awaitTermination(Duration.ofSeconds(1));
                return;
            } catch (TimeoutException | InterruptedException ignored) {
                // Finish shutdown before archiving samples or releasing the plan.
            } catch (ExecutionException | NullPointerException finishedOrNotStarted) {
                return;
            }
        }
    }

    public ListedHashTree buildTestPlanTree(Project project, LiveMetricsCollector metricsCollector) {
        return buildTestPlanTree(project, metricsCollector, false);
    }

    public ListedHashTree buildTestPlanTree(Project project, LiveMetricsCollector metricsCollector, boolean isExport) {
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
        if (isExport && project.getGlobalHeaders() != null && !project.getGlobalHeaders().isEmpty()) {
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
        threadGroup.setProperty(org.apache.jmeter.threads.AbstractThreadGroup.ON_SAMPLE_ERROR,
                vuser.isContinueOnError()
                        ? org.apache.jmeter.threads.AbstractThreadGroup.ON_SAMPLE_ERROR_CONTINUE
                        : org.apache.jmeter.threads.AbstractThreadGroup.ON_SAMPLE_ERROR_STOPTHREAD);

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
            String csvFilename = vuser.getCsvFilePath().trim();
            if (isExport) {
                try {
                    csvFilename = Paths.get(csvFilename).getFileName().toString();
                } catch (Exception ignored) {
                    csvFilename = "vusers.csv";
                }
            }
            csvDataSet.setProperty("filename", csvFilename);
            csvDataSet.setProperty("variableNames", vuser.getCsvVariableNames() != null ? vuser.getCsvVariableNames().trim() : "");
            csvDataSet.setProperty("delimiter", vuser.getCsvDelimiter());
            csvDataSet.setProperty("quotedData", false);
            csvDataSet.setProperty("recycle", vuser.isRecycleOnEOF());
            csvDataSet.setProperty("stopThread", vuser.isStopThreadOnEOF());
            csvDataSet.setProperty("shareMode", vuser.getSharingMode());
            csvDataSet.setProperty("ignoreFirstLine", true); // treat first line as header if variables not defined
            threadGroupTree.add(csvDataSet);
        }

        // Path Sanitizer: Only strips quotes from HTTP request path; does not touch vars, body, headers or query
        JSR223PreProcessor pathSanitizer = new JSR223PreProcessor();
        pathSanitizer.setName("Path Sanitizer");
        pathSanitizer.setProperty("scriptLanguage", "groovy");
        pathSanitizer.setProperty("cacheKey", "true");
        pathSanitizer.setProperty("script",
                "if (sampler instanceof org.apache.jmeter.protocol.http.sampler.HTTPSamplerBase) {\n" +
                "    String p = sampler.getPath();\n" +
                "    if (p != null) {\n" +
                "        int splitIdx = p.indexOf('?');\n" +
                "        int hashIdx = p.indexOf('#');\n" +
                "        if (splitIdx == -1 || (hashIdx != -1 && hashIdx < splitIdx)) splitIdx = hashIdx;\n" +
                "        String pathPart = splitIdx != -1 ? p.substring(0, splitIdx) : p;\n" +
                "        String queryPart = splitIdx != -1 ? p.substring(splitIdx) : \"\";\n" +
                "        pathPart = pathPart.replaceAll('\\\\$\\\\{([a-zA-Z0-9_.-]+)\\\\}') { match, varName ->\n" +
                "            String val = vars.get(varName);\n" +
                "            if (val != null) return val.replace('\"', '').replace('%22', '');\n" +
                "            return match;\n" +
                "        };\n" +
                "        pathPart = pathPart.replace('\"', '').replace('%22', '');\n" +
                "        sampler.setPath(pathPart + queryPart);\n" +
                "    }\n" +
                "}");
        threadGroupTree.add(pathSanitizer);

        // 6. Listeners
        Map<String, Long> stepMaxResponseTimes = new ConcurrentHashMap<>();
        if (metricsCollector != null) {
            LiveSampleListener liveListener = new LiveSampleListener(metricsCollector, vuser.getThreadCount(), stepMaxResponseTimes);
            threadGroupTree.add(liveListener);
        }
        if (isExport) {
            ResultCollector summaryReport = new ResultCollector();
            summaryReport.setName("Summary Report");
            testPlanTree.add(summaryReport);

            ResultCollector viewResults = new ResultCollector();
            viewResults.setName("View Results Tree");
            testPlanTree.add(viewResults);
        }

        if (vuser.getIntervalMs() > 0) {
            ConstantTimer globalTimer = new ConstantTimer();
            globalTimer.setName("Run Interval (" + vuser.getIntervalMs() + "ms)");
            globalTimer.setDelay(String.valueOf(vuser.getIntervalMs()));
            threadGroupTree.add(globalTimer);
        }

        // 7. Test Modules and Test Cases (EchoAPI structure)
        for (TestModule module : project.getModules()) {
            if (!module.isEnabled()) continue;

            for (TestCase testCase : module.getTestCases()) {
                if (!testCase.isEnabled() || testCase.getSteps() == null) continue;

                for (TestStep step : testCase.getSteps()) {
                    addStepToTree(threadGroupTree,
                            activeEnvironment != null ? activeEnvironment.getBaseUrl() : project.getBaseUrl(),
                            activeEnvironment != null,
                            module.getName(), testCase.getName(), step, project.getGlobalHeaders(), isExport,
                            stepMaxResponseTimes);
                }
            }
        }

        return rootTree;
    }

    public void exportToJmx(Project project, OutputStream out) throws Exception {
        String xml = JMeterPlanXmlGenerator.generateJmxXml(project);
        out.write(xml.getBytes(StandardCharsets.UTF_8));
    }

    public void exportProjectToZip(Project project, File targetZipFile) throws Exception {
        ensureInitialized();
        String safeName = project.getName() == null || project.getName().trim().isEmpty()
                ? "test_plan"
                : project.getName().replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (safeName.isEmpty()) safeName = "test_plan";

        String jmxFileName = safeName + ".jmx";
        String jsonFileName = safeName + ".json";

        ByteArrayOutputStream jmxBaos = new ByteArrayOutputStream();
        exportToJmx(project, jmxBaos);
        byte[] jmxBytes = jmxBaos.toByteArray();

        byte[] jsonBytes = com.loadtest.util.ProjectStorage.toJsonBytes(project);

        // Check CSV
        VUserConfig vuser = project.getVuserConfig();
        String csvFileName = null;
        byte[] csvBytes = null;
        if (vuser != null && vuser.isUseCsvData() && vuser.getCsvFilePath() != null && !vuser.getCsvFilePath().trim().isEmpty()) {
            File sourceCsv = new File(vuser.getCsvFilePath().trim());
            if (sourceCsv.exists() && sourceCsv.isFile()) {
                csvFileName = sourceCsv.getName();
                csvBytes = Files.readAllBytes(sourceCsv.toPath());
            }
        }

        // Scripts & Readme
        String runBatContent = buildRunBatContent(jmxFileName);
        String runShContent = buildRunShContent(jmxFileName);
        String readmeContent = buildReadmeContent(project, jmxFileName, csvFileName);

        File parent = targetZipFile.getParentFile();
        if (parent != null) Files.createDirectories(parent.toPath());

        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(targetZipFile), StandardCharsets.UTF_8)) {
            // 1. JMX Test Plan
            addZipEntry(zos, jmxFileName, jmxBytes);

            // 2. CSV Data (if any)
            if (csvBytes != null && csvFileName != null) {
                addZipEntry(zos, csvFileName, csvBytes);
            }

            // 3. run.bat
            addZipEntry(zos, "run.bat", runBatContent.getBytes(StandardCharsets.UTF_8));

            // 4. run.sh
            addZipEntry(zos, "run.sh", runShContent.getBytes(StandardCharsets.UTF_8));

            // 5. README.md
            addZipEntry(zos, "README.md", readmeContent.getBytes(StandardCharsets.UTF_8));

            // 6. Project JSON backup
            if (jsonBytes != null) {
                addZipEntry(zos, jsonFileName, jsonBytes);
            }
        }
    }

    private void addZipEntry(ZipOutputStream zos, String entryName, byte[] data) throws IOException {
        ZipEntry entry = new ZipEntry(entryName);
        zos.putNextEntry(entry);
        zos.write(data);
        zos.closeEntry();
    }

    private String buildRunBatContent(String jmxFileName) {
        return "@echo off\r\n" +
                "chcp 65001 >nul\r\n" +
                "setlocal\r\n" +
                "echo ===============================================================================\r\n" +
                "echo                EchoLoad - Apache JMeter CLI Runner\r\n" +
                "echo ===============================================================================\r\n" +
                "echo.\r\n" +
                "set JMX_FILE=%~dp0" + jmxFileName + "\r\n" +
                "set REPORT_DIR=%~dp0report\r\n" +
                "set RESULTS_JTL=%REPORT_DIR%\\results.jtl\r\n" +
                "set HTML_DIR=%REPORT_DIR%\\html-report\r\n" +
                "\r\n" +
                "if not exist \"%REPORT_DIR%\" mkdir \"%REPORT_DIR%\"\r\n" +
                "\r\n" +
                "echo [1/3] Checking JMeter CLI command...\r\n" +
                "where jmeter >nul 2>nul\r\n" +
                "if %ERRORLEVEL% neq 0 (\r\n" +
                "    echo [ERROR] 'jmeter' command not found in PATH!\r\n" +
                "    echo Please make sure Apache JMeter is installed and its 'bin' directory is added to PATH.\r\n" +
                "    echo Example: set PATH=C:\\apache-jmeter-5.6.3\\bin;%%PATH%%\r\n" +
                "    echo.\r\n" +
                "    pause\r\n" +
                "    exit /b 1\r\n" +
                ")\r\n" +
                "\r\n" +
                "echo [2/3] Running Load Test from: " + jmxFileName + "\r\n" +
                "echo Output JTL: %RESULTS_JTL%\r\n" +
                "echo Output HTML Report: %HTML_DIR%\r\n" +
                "echo.\r\n" +
                "jmeter -n -t \"%JMX_FILE%\" -l \"%RESULTS_JTL%\" -e -o \"%HTML_DIR%\"\r\n" +
                "\r\n" +
                "echo.\r\n" +
                "echo ===============================================================================\r\n" +
                "echo [3/3] Load Test Completed!\r\n" +
                "echo HTML Report generated at: %HTML_DIR%\\index.html\r\n" +
                "echo ===============================================================================\r\n" +
                "echo.\r\n" +
                "pause\r\n";
    }

    private String buildRunShContent(String jmxFileName) {
        return "#!/usr/bin/env bash\n" +
                "set -e\n" +
                "DIR=\"$( cd \"$( dirname \"${BASH_SOURCE[0]}\" )\" >/dev/null 2>&1 && pwd )\"\n" +
                "JMX_FILE=\"$DIR/" + jmxFileName + "\"\n" +
                "REPORT_DIR=\"$DIR/report\"\n" +
                "RESULTS_JTL=\"$REPORT_DIR/results.jtl\"\n" +
                "HTML_DIR=\"$REPORT_DIR/html-report\"\n" +
                "\n" +
                "mkdir -p \"$REPORT_DIR\"\n" +
                "\n" +
                "echo \"===============================================================================\"\n" +
                "echo \"               EchoLoad - Apache JMeter CLI Runner\"\n" +
                "echo \"===============================================================================\"\n" +
                "echo \"Target JMX: $JMX_FILE\"\n" +
                "echo \"\"\n" +
                "if ! command -v jmeter &> /dev/null; then\n" +
                "    echo \"[ERROR] 'jmeter' command not found in PATH!\"\n" +
                "    echo \"Please install Apache JMeter and add its bin folder to PATH.\"\n" +
                "    exit 1\n" +
                "fi\n" +
                "\n" +
                "jmeter -n -t \"$JMX_FILE\" -l \"$RESULTS_JTL\" -e -o \"$HTML_DIR\"\n" +
                "\n" +
                "echo \"\"\n" +
                "echo \"===============================================================================\"\n" +
                "echo \"Load Test Completed!\"\n" +
                "echo \"HTML Report generated at: $HTML_DIR/index.html\"\n" +
                "echo \"===============================================================================\"\n";
    }

    private String buildReadmeContent(Project project, String jmxFileName, String csvFileName) {
        StringBuilder sb = new StringBuilder();
        sb.append("# ").append(project.getName()).append(" - JMeter Load Test Bundle\n\n");
        sb.append("This standalone JMeter test suite was exported from **EchoLoad**.\n\n");
        sb.append("## Files Included:\n");
        sb.append("- `").append(jmxFileName).append("`: Official Apache JMeter Test Plan XML.\n");
        if (csvFileName != null) {
            sb.append("- `").append(csvFileName).append("`: Virtual User dataset (CSV) used by CSV Data Set Config.\n");
        }
        sb.append("- `run.bat`: One-click runner for Windows (CLI non-GUI + HTML dashboard report).\n");
        sb.append("- `run.sh`: One-click runner for Linux / macOS.\n");
        sb.append("- `").append(project.getName().replaceAll("[\\\\/:*?\"<>|]", "_")).append(".json`: EchoLoad project configuration file.\n\n");
        sb.append("## How to Run:\n\n");
        sb.append("### 1. One-Click Execution (CLI Non-GUI Mode)\n");
        sb.append("- **Windows**: Double-click `run.bat` or execute in Command Prompt.\n");
        sb.append("- **Linux/macOS**: Run `chmod +x run.sh && ./run.sh` in Terminal.\n\n");
        sb.append("### 2. Run via Apache JMeter GUI\n");
        sb.append("```bash\n");
        sb.append("jmeter -t ").append(jmxFileName).append("\n");
        sb.append("```\n");
        sb.append("This opens the Test Plan directly in the JMeter GUI with pre-configured View Results Tree and Summary Report listeners.\n\n");
        sb.append("### 3. Manual Command Line Execution\n");
        sb.append("```bash\n");
        sb.append("jmeter -n -t ").append(jmxFileName).append(" -l report/results.jtl -e -o report/html-report\n");
        sb.append("```\n");
        return sb.toString();
    }

    private void addStepToTree(ListedHashTree parentTree, String defaultBaseUrl, boolean useEnvironmentBase,
                               String moduleName, String caseName, TestStep step,
                               List<KeyValuePair> globalHeaders, boolean isExport,
                               Map<String, Long> stepMaxResponseTimes) {
        if (!step.isEnabled()) return;

        String stepFullName = "[" + moduleName + " > " + caseName + "] " + step.getName();
        ConditionConfig condition = step.getCondition();
        if (condition != null) {
            IfController controller = new IfController();
            controller.setName(stepFullName);
            controller.setCondition(JMeterCondition.expression(condition));
            controller.setUseExpression(true);
            controller.setEvaluateAll(false);
            ListedHashTree branch = (ListedHashTree) parentTree.add(controller);
            if (condition.getSteps() != null) {
                for (TestStep child : condition.getSteps()) {
                    addStepToTree(branch, defaultBaseUrl, useEnvironmentBase, moduleName, caseName,
                            child, globalHeaders, isExport, stepMaxResponseTimes);
                }
            }
            return;
        }

        HttpRequestConfig req = step.getRequest();
        HTTPSamplerProxy sampler = new HTTPSamplerProxy();
        // Keep each step isolated in its own controller so step-specific config
        // elements cannot leak into another request.
        GenericController stepController = new GenericController();
        stepController.setName(stepFullName);
        ListedHashTree stepTree = (ListedHashTree) parentTree.add(stepController);

        sampler.setName(stepFullName);

        // Keep legacy absolute step URLs when no environment profile is configured.
        // Once a profile is selected, its base URL intentionally replaces the origin.
        String rawTarget = normalizeMustacheVars(req.getResolvedUrl());
        String targetUrl = useEnvironmentBase
                ? resolveUrl(rawTarget, defaultBaseUrl)
                : resolveRelativeUrl(rawTarget, defaultBaseUrl);

        parseAndApplyUrlToSampler(sampler, targetUrl);

        sampler.setMethod(req.getMethod().name());
        sampler.setFollowRedirects(true);
        sampler.setUseKeepAlive(true);
        if (isLikelyDownloadUrl(targetUrl)) {
            // Stream large downloads without retaining the payload in SampleResult.
            // JMeter still consumes the whole response and records its byte count and MD5.
            sampler.setMD5(true);
        }
        int timeoutMs = requestTimeoutForUrl(targetUrl, req.getTimeoutMs());
        sampler.setConnectTimeout(String.valueOf(timeoutMs));
        sampler.setResponseTimeout(String.valueOf(timeoutMs));

        // Query parameters
        if (req.getQueryParams() != null) {
            for (KeyValuePair param : req.getQueryParams()) {
                if (param.isEnabled() && param.getKey() != null && !param.getKey().trim().isEmpty()) {
                    sampler.addArgument(normalizeMustacheVars(param.getKey().trim()), normalizeMustacheVars(param.getValue() != null ? param.getValue() : ""));
                }
            }
        }

        // Body Content
        if (req.getBodyType() != HttpRequestConfig.BodyType.NONE && req.getBody() != null && !req.getBody().isEmpty()) {
            sampler.setPostBodyRaw(true);
            sampler.addNonEncodedArgument("", normalizeMustacheVars(req.getBody()), "");
        }

        // Step-specific headers must be inserted before the sampler. JMeter's
        // compiler processes ListedHashTree in order when collecting configs.
        if (isExport && req.getHeaders() != null && !req.getHeaders().isEmpty()) {
            HeaderManager stepHeaderManager = new HeaderManager();
            stepHeaderManager.setName(step.getName() + " Headers");
            Map<String, String> normalizedHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            addEnabledHeaders(normalizedHeaders, req.getHeaders());
            normalizedHeaders.forEach((key, value) -> stepHeaderManager.add(new Header(key, value)));
            stepTree.add(stepHeaderManager);
        }

        ListedHashTree samplerTree = (ListedHashTree) stepTree.add(sampler);

        if (!isExport) {
            Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            addEnabledHeaders(headers, globalHeaders);
            addEnabledHeaders(headers, req.getHeaders());
            if (!headers.isEmpty()) samplerTree.add(new RequestHeadersPreProcessor(headers));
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

    private static void addEnabledHeaders(Map<String, String> target, List<KeyValuePair> headers) {
        if (headers == null) return;
        for (KeyValuePair header : headers) {
            if (header.isEnabled() && header.getKey() != null && !header.getKey().isBlank()) {
                target.put(header.getKey().trim(),
                        normalizeMustacheVars(header.getValue() == null ? "" : header.getValue()));
            }
        }
    }

    private static final class RequestHeadersPreProcessor extends AbstractTestElement implements PreProcessor {
        private static final Pattern VARIABLE = Pattern.compile("\\$\\{([^}]+)}");
        private final Map<String, String> headers;

        private RequestHeadersPreProcessor(Map<String, String> headers) {
            this.headers = Map.copyOf(headers);
            setName("Apply request headers");
        }

        @Override
        public Object clone() {
            return new RequestHeadersPreProcessor(headers);
        }

        @Override
        public void process() {
            var context = getThreadContext();
            if (!(context.getCurrentSampler() instanceof HTTPSamplerBase sampler)) return;
            var vars = context.getVariables();
            HeaderManager manager = new HeaderManager();
            headers.forEach((name, template) -> {
                String value = VARIABLE.matcher(template).replaceAll(match -> {
                    String resolved = vars.get(match.group(1));
                    return Matcher.quoteReplacement(resolved == null ? match.group() : resolved);
                });
                manager.add(new Header(name, value));
            });
            sampler.setHeaderManager(manager);
        }
    }

    public static String normalizeMustacheVars(String input) {
        if (input == null || !input.contains("{{")) return input;
        return input.replaceAll("\\{\\{\\s*([a-zA-Z0-9_.-]+)\\s*\\}\\}", "\\${$1}");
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

            String responseBody = "";
            if (result instanceof org.apache.jmeter.protocol.http.sampler.HTTPSampleResult httpResponse) {
                String contentType = httpResponse.getContentType();
                if (shouldCaptureResponseBody(contentType)) {
                    responseBody = result.getResponseDataAsString();
                } else {
                    responseBody = "[Binary response omitted; " + Math.max(0, result.getBytesAsLong())
                            + " bytes received; " + (contentType == null ? "unknown content type" : contentType) + "]";
                }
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
                    responseBody,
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

    private int requestTimeoutForUrl(String url, int configuredTimeoutMs) {
        int timeout = Math.max(1000, configuredTimeoutMs);
        boolean likelyDownload = isLikelyDownloadUrl(url);
        return likelyDownload && timeout <= 10000 ? 600000 : timeout;
    }

    private boolean isLikelyDownloadUrl(String url) {
        if (url == null) return false;
        String path = url.split("[?#]", 2)[0].toLowerCase(java.util.Locale.ROOT);
        return path.matches(".*\\.(apk|aab|zip|gz|tgz|tar|7z|rar|pdf|dmg|exe|msi|iso|bin)$");
    }

    private static boolean shouldCaptureResponseBody(String contentType) {
        if (contentType == null || contentType.isBlank()) return true;
        String mimeType = contentType.toLowerCase(java.util.Locale.ROOT).split(";", 2)[0].trim();
        return mimeType.startsWith("text/") || mimeType.equals("application/json")
                || mimeType.endsWith("+json") || mimeType.equals("application/xml")
                || mimeType.endsWith("+xml") || mimeType.contains("javascript")
                || mimeType.equals("application/x-www-form-urlencoded")
                || mimeType.equals("application/graphql");
    }

    private void parseAndApplyUrlToSampler(HTTPSamplerProxy sampler, String targetUrl) {
        if (targetUrl == null) targetUrl = "";
        String s = targetUrl.trim();

        // 1. Protocol
        String protocol = "http";
        if (s.toLowerCase().startsWith("https://")) {
            protocol = "https";
            s = s.substring(8);
        } else if (s.toLowerCase().startsWith("http://")) {
            protocol = "http";
            s = s.substring(7);
        }
        sampler.setProtocol(protocol);

        // 2. Separate host:port from path
        int slashIdx = s.indexOf('/');
        String hostPart = slashIdx != -1 ? s.substring(0, slashIdx) : s;
        String pathPart = slashIdx != -1 ? s.substring(slashIdx) : "/";

        // 3. Domain and Port
        if (hostPart.contains(":")) {
            String[] parts = hostPart.split(":", 2);
            sampler.setDomain(parts[0]);
            try {
                sampler.setPort(Integer.parseInt(parts[1]));
            } catch (Exception ignored) {
            }
        } else {
            sampler.setDomain(hostPart);
        }

        // 4. Path (preserves JMeter variables like ${employee_id}, removes double quotes)
        int qIdx = pathPart.indexOf('?');
        if (qIdx != -1) {
            pathPart = pathPart.substring(0, qIdx).replace("\"", "").replace("%22", "") + pathPart.substring(qIdx);
        } else {
            pathPart = pathPart.replace("\"", "").replace("%22", "");
        }
        sampler.setPath(pathPart.isEmpty() ? "/" : pathPart);
    }

}
