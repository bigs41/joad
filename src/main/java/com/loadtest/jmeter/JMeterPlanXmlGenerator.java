package com.loadtest.jmeter;

import com.loadtest.model.*;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.List;

/**
 * Generates canonical, fully compliant Apache JMeter Test Plan (.jmx) XML documents
 * compatible with Apache JMeter 5.x GUI and CLI.
 */
public class JMeterPlanXmlGenerator {

    public static String generateJmxXml(Project project) {
        StringBuilder sb = new StringBuilder(8192);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<jmeterTestPlan version=\"1.2\" properties=\"5.0\" jmeter=\"5.6.3\">\n");
        sb.append("  <hashTree>\n");

        EnvironmentProfile activeEnv = getActiveEnvironment(project);
        String defaultBaseUrl = activeEnv != null && activeEnv.getBaseUrl() != null && !activeEnv.getBaseUrl().trim().isEmpty()
                ? activeEnv.getBaseUrl().trim()
                : (project.getBaseUrl() != null ? project.getBaseUrl().trim() : "");

        // 1. TestPlan
        String planName = project.getName() != null && !project.getName().trim().isEmpty() ? project.getName() : "EchoLoad Test Plan";
        sb.append("    <TestPlan guiclass=\"TestPlanGui\" testclass=\"TestPlan\" testname=\"")
                .append(escapeXml(planName)).append("\" enabled=\"true\">\n");
        sb.append("      <stringProp name=\"TestPlan.comments\">Exported from EchoLoad JMeter Load Tester</stringProp>\n");
        sb.append("      <boolProp name=\"TestPlan.functional_mode\">false</boolProp>\n");
        sb.append("      <boolProp name=\"TestPlan.tearDown_on_shutdown\">true</boolProp>\n");
        sb.append("      <boolProp name=\"TestPlan.serialize_threadgroups\">false</boolProp>\n");
        sb.append("      <elementProp name=\"TestPlan.user_defined_variables\" elementType=\"Arguments\" guiclass=\"ArgumentsPanel\" testclass=\"Arguments\" testname=\"User Defined Variables\" enabled=\"true\">\n");
        sb.append("        <collectionProp name=\"Arguments.arguments\">\n");

        if (activeEnv != null && activeEnv.getVariables() != null) {
            for (KeyValuePair kv : activeEnv.getVariables()) {
                if (kv.isEnabled() && kv.getKey() != null && !kv.getKey().trim().isEmpty()) {
                    sb.append("          <elementProp name=\"").append(escapeXml(kv.getKey().trim()))
                            .append("\" elementType=\"Argument\">\n");
                    sb.append("            <stringProp name=\"Argument.name\">").append(escapeXml(kv.getKey().trim())).append("</stringProp>\n");
                    sb.append("            <stringProp name=\"Argument.value\">").append(escapeXml(kv.getValue() != null ? kv.getValue() : "")).append("</stringProp>\n");
                    sb.append("            <stringProp name=\"Argument.metadata\">=</stringProp>\n");
                    sb.append("          </elementProp>\n");
                }
            }
        }
        sb.append("        </collectionProp>\n");
        sb.append("      </elementProp>\n");
        sb.append("      <stringProp name=\"TestPlan.user_define_classpath\"></stringProp>\n");
        sb.append("    </TestPlan>\n");
        sb.append("    <hashTree>\n");

        // 2. CookieManager
        sb.append("      <CookieManager guiclass=\"CookiePanel\" testclass=\"CookieManager\" testname=\"HTTP Cookie Manager\" enabled=\"true\">\n");
        sb.append("        <collectionProp name=\"CookieManager.cookies\"/>\n");
        sb.append("        <boolProp name=\"CookieManager.clearEachIteration\">false</boolProp>\n");
        sb.append("        <boolProp name=\"CookieManager.controlledByThreadGroup\">false</boolProp>\n");
        sb.append("      </CookieManager>\n");
        sb.append("      <hashTree/>\n");

        // 3. Global Headers
        if (project.getGlobalHeaders() != null && !project.getGlobalHeaders().isEmpty()) {
            sb.append("      <HeaderManager guiclass=\"HeaderPanel\" testclass=\"HeaderManager\" testname=\"Global Header Manager\" enabled=\"true\">\n");
            sb.append("        <collectionProp name=\"HeaderManager.headers\">\n");
            for (KeyValuePair kv : project.getGlobalHeaders()) {
                if (kv.isEnabled() && kv.getKey() != null && !kv.getKey().trim().isEmpty()) {
                    sb.append("          <elementProp name=\"\" elementType=\"Header\">\n");
                    sb.append("            <stringProp name=\"Header.name\">").append(escapeXml(kv.getKey().trim())).append("</stringProp>\n");
                    sb.append("            <stringProp name=\"Header.value\">").append(escapeXml(kv.getValue() != null ? kv.getValue() : "")).append("</stringProp>\n");
                    sb.append("          </elementProp>\n");
                }
            }
            sb.append("        </collectionProp>\n");
            sb.append("      </HeaderManager>\n");
            sb.append("      <hashTree/>\n");
        }

        // 4. ThreadGroup
        VUserConfig vuser = project.getVuserConfig() != null ? project.getVuserConfig() : new VUserConfig();
        int threadCount = Math.max(1, vuser.getThreadCount());
        int rampUp = Math.max(0, vuser.getRampUpSeconds());
        boolean isDuration = vuser.isDurationBased();
        int duration = Math.max(1, vuser.getDurationSeconds());
        int loopCount = isDuration ? -1 : Math.max(1, vuser.getLoopCount());

        sb.append("      <ThreadGroup guiclass=\"ThreadGroupGui\" testclass=\"ThreadGroup\" testname=\"VUser Pool (")
                .append(threadCount).append(" Users)\" enabled=\"true\">\n");
        sb.append("        <stringProp name=\"ThreadGroup.on_sample_error\">continue</stringProp>\n");
        sb.append("        <elementProp name=\"ThreadGroup.main_controller\" elementType=\"LoopController\" guiclass=\"LoopControlPanel\" testclass=\"LoopController\" testname=\"Loop Controller\" enabled=\"true\">\n");
        sb.append("          <boolProp name=\"LoopController.continue_forever\">").append(isDuration).append("</boolProp>\n");
        sb.append("          <stringProp name=\"LoopController.loops\">").append(loopCount).append("</stringProp>\n");
        sb.append("        </elementProp>\n");
        sb.append("        <stringProp name=\"ThreadGroup.num_threads\">").append(threadCount).append("</stringProp>\n");
        sb.append("        <stringProp name=\"ThreadGroup.ramp_time\">").append(rampUp).append("</stringProp>\n");
        sb.append("        <boolProp name=\"ThreadGroup.scheduler\">").append(isDuration).append("</boolProp>\n");
        sb.append("        <stringProp name=\"ThreadGroup.duration\">").append(duration).append("</stringProp>\n");
        sb.append("        <stringProp name=\"ThreadGroup.delay\">0</stringProp>\n");
        sb.append("        <boolProp name=\"ThreadGroup.same_user_on_next_iteration\">true</boolProp>\n");
        sb.append("      </ThreadGroup>\n");
        sb.append("      <hashTree>\n");

        // 5. CSV Data Set Config (if enabled)
        if (vuser.isUseCsvData() && vuser.getCsvFilePath() != null && !vuser.getCsvFilePath().trim().isEmpty()) {
            String csvFilename;
            try {
                csvFilename = Paths.get(vuser.getCsvFilePath().trim()).getFileName().toString();
            } catch (Exception e) {
                csvFilename = "vusers.csv";
            }
            sb.append("        <CSVDataSet guiclass=\"TestBeanGUI\" testclass=\"CSVDataSet\" testname=\"CSV Data Set (VUser Data)\" enabled=\"true\">\n");
            sb.append("          <stringProp name=\"delimiter\">").append(escapeXml(vuser.getCsvDelimiter())).append("</stringProp>\n");
            sb.append("          <stringProp name=\"fileEncoding\">UTF-8</stringProp>\n");
            sb.append("          <stringProp name=\"filename\">").append(escapeXml(csvFilename)).append("</stringProp>\n");
            sb.append("          <boolProp name=\"ignoreFirstLine\">true</boolProp>\n");
            sb.append("          <boolProp name=\"quotedData\">false</boolProp>\n");
            sb.append("          <boolProp name=\"recycle\">").append(vuser.isRecycleOnEOF()).append("</boolProp>\n");
            sb.append("          <stringProp name=\"shareMode\">").append(escapeXml(vuser.getSharingMode())).append("</stringProp>\n");
            sb.append("          <boolProp name=\"stopThread\">").append(vuser.isStopThreadOnEOF()).append("</boolProp>\n");
            sb.append("          <stringProp name=\"variableNames\">").append(escapeXml(vuser.getCsvVariableNames() != null ? vuser.getCsvVariableNames() : "")).append("</stringProp>\n");
            sb.append("        </CSVDataSet>\n");
            sb.append("        <hashTree/>\n");
        }

        // Path Sanitizer: Only strips quotes from HTTP request path; does not touch vars, body, headers or query
        sb.append("        <JSR223PreProcessor guiclass=\"TestBeanGUI\" testclass=\"JSR223PreProcessor\" testname=\"Path Sanitizer\" enabled=\"true\">\n");
        sb.append("          <stringProp name=\"scriptLanguage\">groovy</stringProp>\n");
        sb.append("          <stringProp name=\"parameters\"></stringProp>\n");
        sb.append("          <stringProp name=\"filename\"></stringProp>\n");
        sb.append("          <stringProp name=\"cacheKey\">true</stringProp>\n");
        sb.append("          <stringProp name=\"script\">if (sampler instanceof org.apache.jmeter.protocol.http.sampler.HTTPSamplerBase) {\n");
        sb.append("    String p = sampler.getPath();\n");
        sb.append("    if (p != null) {\n");
        sb.append("        int splitIdx = p.indexOf(&apos;?&apos;);\n");
        sb.append("        int hashIdx = p.indexOf(&apos;#&apos;);\n");
        sb.append("        if (splitIdx == -1 || (hashIdx != -1 &amp;&amp; hashIdx &lt; splitIdx)) splitIdx = hashIdx;\n");
        sb.append("        String pathPart = splitIdx != -1 ? p.substring(0, splitIdx) : p;\n");
        sb.append("        String queryPart = splitIdx != -1 ? p.substring(splitIdx) : &quot;&quot;;\n");
        sb.append("        pathPart = pathPart.replaceAll(&apos;\\$\\{([a-zA-Z0-9_.-]+)\\}&apos;) { match, varName -&gt;\n");
        sb.append("            String val = vars.get(varName);\n");
        sb.append("            if (val != null) return val.replace(&apos;&quot;&apos;, &apos;&apos;).replace(&apos;%22&apos;, &apos;&apos;);\n");
        sb.append("            return match;\n");
        sb.append("        };\n");
        sb.append("        pathPart = pathPart.replace(&apos;&quot;&apos;, &apos;&apos;).replace(&apos;%22&apos;, &apos;&apos;);\n");
        sb.append("        sampler.setPath(pathPart + queryPart);\n");
        sb.append("    }\n");
        sb.append("}</stringProp>\n");
        sb.append("        </JSR223PreProcessor>\n");
        sb.append("        <hashTree/>\n");

        // 6. Test Modules & Cases
        if (project.getModules() != null) {
            for (TestModule module : project.getModules()) {
                if (!module.isEnabled() || module.getTestCases() == null) continue;
                for (TestCase testCase : module.getTestCases()) {
                    if (!testCase.isEnabled() || testCase.getSteps() == null) continue;
                    for (TestStep step : testCase.getSteps()) {
                        appendStepXml(sb, module.getName(), testCase.getName(), step, defaultBaseUrl);
                    }
                }
            }
        }

        // 7. Standard Listeners
        appendStandardListeners(sb);

        // Close ThreadGroup hashTree
        sb.append("      </hashTree>\n");
        // Close TestPlan hashTree
        sb.append("    </hashTree>\n");
        // Close jmeterTestPlan
        sb.append("  </hashTree>\n");
        sb.append("</jmeterTestPlan>\n");

        return sb.toString();
    }

    private static void appendStepXml(StringBuilder sb, String modName, String caseName, TestStep step, String defaultBaseUrl) {
        if (!step.isEnabled()) return;

        String stepFullName = "[" + modName + " > " + caseName + "] " + step.getName();
        ConditionConfig condition = step.getCondition();
        if (condition != null) {
            sb.append("        <IfController guiclass=\"IfControllerPanel\" testclass=\"IfController\" testname=\"")
                    .append(escapeXml(stepFullName)).append("\" enabled=\"true\">\n");
            // Write the expression verbatim (apart from XML escaping), including its Groovy newlines.
            sb.append("          <stringProp name=\"IfController.condition\">")
                    .append(escapeXml(JMeterCondition.expression(condition))).append("</stringProp>\n");
            sb.append("          <boolProp name=\"IfController.evaluateAll\">false</boolProp>\n");
            sb.append("          <boolProp name=\"IfController.useExpression\">true</boolProp>\n");
            sb.append("        </IfController>\n");
            sb.append("        <hashTree>\n");
            if (condition.getSteps() != null) {
                for (TestStep child : condition.getSteps()) {
                    appendStepXml(sb, modName, caseName, child, defaultBaseUrl);
                }
            }
            sb.append("        </hashTree>\n");
            return;
        }

        HttpRequestConfig req = step.getRequest() != null ? step.getRequest() : new HttpRequestConfig();

        // Step Controller
        sb.append("        <GenericController guiclass=\"LogicControllerGui\" testclass=\"GenericController\" testname=\"")
                .append(escapeXml(stepFullName)).append("\" enabled=\"true\"/>\n");
        sb.append("        <hashTree>\n");

        // Step Headers
        if (req.getHeaders() != null && !req.getHeaders().isEmpty()) {
            sb.append("          <HeaderManager guiclass=\"HeaderPanel\" testclass=\"HeaderManager\" testname=\"")
                    .append(escapeXml(step.getName())).append(" Headers\" enabled=\"true\">\n");
            sb.append("            <collectionProp name=\"HeaderManager.headers\">\n");
            for (KeyValuePair kv : req.getHeaders()) {
                if (kv.isEnabled() && kv.getKey() != null && !kv.getKey().trim().isEmpty()) {
                    sb.append("              <elementProp name=\"\" elementType=\"Header\">\n");
                    sb.append("                <stringProp name=\"Header.name\">").append(escapeXml(kv.getKey().trim())).append("</stringProp>\n");
                    sb.append("                <stringProp name=\"Header.value\">").append(escapeXml(kv.getValue() != null ? kv.getValue() : "")).append("</stringProp>\n");
                    sb.append("              </elementProp>\n");
                }
            }
            sb.append("            </collectionProp>\n");
            sb.append("          </HeaderManager>\n");
            sb.append("          <hashTree/>\n");
        }

        // Delay timer if > 0
        if (step.getDelayMs() > 0) {
            sb.append("          <ConstantTimer guiclass=\"ConstantTimerGui\" testclass=\"ConstantTimer\" testname=\"Step Delay\" enabled=\"true\">\n");
            sb.append("            <stringProp name=\"ConstantTimer.delay\">").append(step.getDelayMs()).append("</stringProp>\n");
            sb.append("          </ConstantTimer>\n");
            sb.append("          <hashTree/>\n");
        }

        // HTTP Sampler Proxy
        ParsedUrl url = parseUrl(req.getResolvedUrl(), defaultBaseUrl);
        boolean isPostRaw = req.getBodyType() == HttpRequestConfig.BodyType.JSON || req.getBodyType() == HttpRequestConfig.BodyType.RAW;

        sb.append("          <HTTPSamplerProxy guiclass=\"HttpTestSampleGui\" testclass=\"HTTPSamplerProxy\" testname=\"")
                .append(escapeXml(stepFullName)).append("\" enabled=\"true\">\n");
        sb.append("            <boolProp name=\"HTTPSampler.postBodyRaw\">").append(isPostRaw).append("</boolProp>\n");
        sb.append("            <elementProp name=\"HTTPsampler.Arguments\" elementType=\"Arguments\">\n");
        sb.append("              <collectionProp name=\"Arguments.arguments\">\n");

        if (isPostRaw) {
            sb.append("                <elementProp name=\"\" elementType=\"HTTPArgument\">\n");
            sb.append("                  <boolProp name=\"HTTPArgument.always_encode\">false</boolProp>\n");
            sb.append("                  <stringProp name=\"Argument.value\">").append(escapeXml(req.getBody() != null ? req.getBody() : "")).append("</stringProp>\n");
            sb.append("                  <stringProp name=\"Argument.metadata\">=</stringProp>\n");
            sb.append("                </elementProp>\n");
        } else if (req.getQueryParams() != null) {
            for (KeyValuePair param : req.getQueryParams()) {
                if (param.isEnabled() && param.getKey() != null && !param.getKey().trim().isEmpty()) {
                    sb.append("                <elementProp name=\"").append(escapeXml(param.getKey().trim())).append("\" elementType=\"HTTPArgument\">\n");
                    sb.append("                  <boolProp name=\"HTTPArgument.always_encode\">true</boolProp>\n");
                    sb.append("                  <stringProp name=\"Argument.name\">").append(escapeXml(param.getKey().trim())).append("</stringProp>\n");
                    sb.append("                  <stringProp name=\"Argument.value\">").append(escapeXml(param.getValue() != null ? param.getValue() : "")).append("</stringProp>\n");
                    sb.append("                  <stringProp name=\"Argument.metadata\">=</stringProp>\n");
                    sb.append("                  <boolProp name=\"HTTPArgument.use_equals\">true</boolProp>\n");
                    sb.append("                </elementProp>\n");
                }
            }
        }

        sb.append("              </collectionProp>\n");
        sb.append("            </elementProp>\n");
        sb.append("            <stringProp name=\"HTTPSampler.domain\">").append(escapeXml(url.domain)).append("</stringProp>\n");
        sb.append("            <stringProp name=\"HTTPSampler.port\">").append(url.port).append("</stringProp>\n");
        sb.append("            <stringProp name=\"HTTPSampler.protocol\">").append(escapeXml(url.protocol)).append("</stringProp>\n");
        sb.append("            <stringProp name=\"HTTPSampler.path\">").append(escapeXml(url.path)).append("</stringProp>\n");
        sb.append("            <stringProp name=\"HTTPSampler.method\">").append(escapeXml(req.getMethod() != null ? req.getMethod().name() : "GET")).append("</stringProp>\n");
        sb.append("            <boolProp name=\"HTTPSampler.follow_redirects\">true</boolProp>\n");
        sb.append("            <boolProp name=\"HTTPSampler.auto_redirects\">false</boolProp>\n");
        sb.append("            <boolProp name=\"HTTPSampler.use_keepalive\">true</boolProp>\n");
        sb.append("            <boolProp name=\"HTTPSampler.DO_MULTIPART_POST\">false</boolProp>\n");
        sb.append("            <stringProp name=\"HTTPSampler.connect_timeout\">").append(req.getTimeoutMs() > 0 ? req.getTimeoutMs() : 10000).append("</stringProp>\n");
        sb.append("            <stringProp name=\"HTTPSampler.response_timeout\">").append(req.getTimeoutMs() > 0 ? req.getTimeoutMs() : 10000).append("</stringProp>\n");
        sb.append("          </HTTPSamplerProxy>\n");
        sb.append("          <hashTree>\n");

        // Assertions
        if (step.getAssertions() != null) {
            for (StepAssertion assertion : step.getAssertions()) {
                if (!assertion.isEnabled()) continue;
                if (assertion.getType() == StepAssertion.Type.STATUS_CODE) {
                    sb.append("            <ResponseAssertion guiclass=\"AssertionGui\" testclass=\"ResponseAssertion\" testname=\"Status Code Assertion\" enabled=\"true\">\n");
                    sb.append("              <collectionProp name=\"Asserion.test_strings\">\n");
                    sb.append("                <stringProp name=\"code\">").append(escapeXml(assertion.getExpectedValue())).append("</stringProp>\n");
                    sb.append("              </collectionProp>\n");
                    sb.append("              <stringProp name=\"Assertion.test_field\">Assertion.response_code</stringProp>\n");
                    sb.append("              <boolProp name=\"Assertion.assume_success\">false</boolProp>\n");
                    sb.append("              <intProp name=\"Assertion.test_type\">8</intProp>\n");
                    sb.append("            </ResponseAssertion>\n");
                    sb.append("            <hashTree/>\n");
                } else if (assertion.getType() == StepAssertion.Type.RESPONSE_TIME_LT) {
                    try {
                        long maxMs = Long.parseLong(assertion.getExpectedValue().trim());
                        sb.append("            <DurationAssertion guiclass=\"DurationAssertionGui\" testclass=\"DurationAssertion\" testname=\"Response Time Assertion\" enabled=\"true\">\n");
                        sb.append("              <stringProp name=\"DurationAssertion.duration\">").append(maxMs).append("</stringProp>\n");
                        sb.append("            </DurationAssertion>\n");
                        sb.append("            <hashTree/>\n");
                    } catch (Exception ignored) {}
                }
            }
        }

        // JSON Variable Extractors
        if (step.getExtractors() != null) {
            for (VariableExtractor extractor : step.getExtractors()) {
                if (!extractor.isEnabled() || extractor.getVariableName() == null || extractor.getVariableName().trim().isEmpty()) continue;
                sb.append("            <JSONPostProcessor guiclass=\"JSONPostProcessorGui\" testclass=\"JSONPostProcessor\" testname=\"Extract ")
                        .append(escapeXml(extractor.getVariableName().trim())).append("\" enabled=\"true\">\n");
                sb.append("              <stringProp name=\"JSONPostProcessor.referenceNames\">").append(escapeXml(extractor.getVariableName().trim())).append("</stringProp>\n");
                sb.append("              <stringProp name=\"JSONPostProcessor.jsonPathExprs\">").append(escapeXml(extractor.getExpression() != null ? extractor.getExpression() : "$")).append("</stringProp>\n");
                sb.append("              <stringProp name=\"JSONPostProcessor.match_numbers\">1</stringProp>\n");
                sb.append("              <stringProp name=\"JSONPostProcessor.defaultValues\">").append(escapeXml(extractor.getDefaultValue() != null ? extractor.getDefaultValue() : "")).append("</stringProp>\n");
                sb.append("            </JSONPostProcessor>\n");
                sb.append("            <hashTree/>\n");
            }
        }

        // Post Script (JSR223 Groovy)
        if (step.getPostScript() != null && !step.getPostScript().trim().isEmpty()) {
            sb.append("            <JSR223PostProcessor guiclass=\"TestBeanGUI\" testclass=\"JSR223PostProcessor\" testname=\"Post-Execution Script\" enabled=\"true\">\n");
            sb.append("              <stringProp name=\"scriptLanguage\">groovy</stringProp>\n");
            sb.append("              <stringProp name=\"parameters\"></stringProp>\n");
            sb.append("              <stringProp name=\"filename\"></stringProp>\n");
            sb.append("              <stringProp name=\"cacheKey\">true</stringProp>\n");
            sb.append("              <stringProp name=\"script\">").append(escapeXml(step.getPostScript())).append("</stringProp>\n");
            sb.append("            </JSR223PostProcessor>\n");
            sb.append("            <hashTree/>\n");
        }

        // Close HTTPSamplerProxy hashTree
        sb.append("          </hashTree>\n");
        // Close GenericController hashTree
        sb.append("        </hashTree>\n");
    }

    private static void appendStandardListeners(StringBuilder sb) {
        // View Results Tree
        sb.append("        <ResultCollector guiclass=\"ViewResultsFullVisualizer\" testclass=\"ResultCollector\" testname=\"View Results Tree\" enabled=\"true\">\n");
        sb.append("          <boolProp name=\"ResultCollector.error_logging\">false</boolProp>\n");
        sb.append("          <objProp>\n");
        sb.append("            <name>saveConfig</name>\n");
        sb.append("            <value class=\"SampleSaveConfiguration\">\n");
        sb.append("              <time>true</time><latency>true</latency><timestamp>true</timestamp><success>true</success>\n");
        sb.append("              <label>true</label><code>true</code><message>true</message><threadName>true</threadName>\n");
        sb.append("              <dataType>true</dataType><encoding>false</encoding><assertions>true</assertions><subresults>true</subresults>\n");
        sb.append("              <responseData>false</responseData><samplerData>false</samplerData><xml>false</xml><fieldNames>true</fieldNames>\n");
        sb.append("              <responseHeaders>false</responseHeaders><requestHeaders>false</requestHeaders><responseDataOnError>false</responseDataOnError>\n");
        sb.append("              <saveAssertionResultsFailureMessage>true</saveAssertionResultsFailureMessage><assertionsResultsToSave>0</assertionsResultsToSave>\n");
        sb.append("              <bytes>true</bytes><sentBytes>true</sentBytes><url>true</url><threadCounts>true</threadCounts>\n");
        sb.append("              <idleTime>true</idleTime><connectTime>true</connectTime>\n");
        sb.append("            </value>\n");
        sb.append("          </objProp>\n");
        sb.append("          <stringProp name=\"filename\"></stringProp>\n");
        sb.append("        </ResultCollector>\n");
        sb.append("        <hashTree/>\n");

        // Summary Report
        sb.append("        <ResultCollector guiclass=\"SummaryReport\" testclass=\"ResultCollector\" testname=\"Summary Report\" enabled=\"true\">\n");
        sb.append("          <boolProp name=\"ResultCollector.error_logging\">false</boolProp>\n");
        sb.append("          <objProp>\n");
        sb.append("            <name>saveConfig</name>\n");
        sb.append("            <value class=\"SampleSaveConfiguration\">\n");
        sb.append("              <time>true</time><latency>true</latency><timestamp>true</timestamp><success>true</success>\n");
        sb.append("              <label>true</label><code>true</code><message>true</message><threadName>true</threadName>\n");
        sb.append("              <dataType>true</dataType><encoding>false</encoding><assertions>true</assertions><subresults>true</subresults>\n");
        sb.append("              <responseData>false</responseData><samplerData>false</samplerData><xml>false</xml><fieldNames>true</fieldNames>\n");
        sb.append("              <responseHeaders>false</responseHeaders><requestHeaders>false</requestHeaders><responseDataOnError>false</responseDataOnError>\n");
        sb.append("              <saveAssertionResultsFailureMessage>true</saveAssertionResultsFailureMessage><assertionsResultsToSave>0</assertionsResultsToSave>\n");
        sb.append("              <bytes>true</bytes><sentBytes>true</sentBytes><url>true</url><threadCounts>true</threadCounts>\n");
        sb.append("              <idleTime>true</idleTime><connectTime>true</connectTime>\n");
        sb.append("            </value>\n");
        sb.append("          </objProp>\n");
        sb.append("          <stringProp name=\"filename\"></stringProp>\n");
        sb.append("        </ResultCollector>\n");
        sb.append("        <hashTree/>\n");
    }

    private static EnvironmentProfile getActiveEnvironment(Project project) {
        if (project == null || project.getEnvironments() == null || project.getActiveEnvironment() == null) {
            return null;
        }
        for (EnvironmentProfile profile : project.getEnvironments()) {
            if (profile.getName() != null && profile.getName().equals(project.getActiveEnvironment())) {
                return profile;
            }
        }
        return null;
    }

    private static class ParsedUrl {
        String protocol = "https";
        String domain = "";
        String port = "";
        String path = "";
    }

    private static ParsedUrl parseUrl(String rawUrl, String defaultBaseUrl) {
        ParsedUrl res = new ParsedUrl();
        if (rawUrl == null) rawUrl = "";
        String target = rawUrl.trim();

        if (!target.startsWith("http://") && !target.startsWith("https://")) {
            if (defaultBaseUrl != null && !defaultBaseUrl.isEmpty()) {
                if (defaultBaseUrl.endsWith("/") && target.startsWith("/")) {
                    target = defaultBaseUrl + target.substring(1);
                } else if (!defaultBaseUrl.endsWith("/") && !target.startsWith("/")) {
                    target = defaultBaseUrl + "/" + target;
                } else {
                    target = defaultBaseUrl + target;
                }
            }
        }

        // Protocol
        if (target.toLowerCase().startsWith("https://")) {
            res.protocol = "https";
            target = target.substring(8);
        } else if (target.toLowerCase().startsWith("http://")) {
            res.protocol = "http";
            target = target.substring(7);
        }

        int slashIdx = target.indexOf('/');
        String hostPart = slashIdx != -1 ? target.substring(0, slashIdx) : target;
        String pathPart = slashIdx != -1 ? target.substring(slashIdx) : "/";

        if (hostPart.contains(":")) {
            String[] parts = hostPart.split(":", 2);
            res.domain = parts[0];
            res.port = parts[1];
        } else {
            res.domain = hostPart;
            res.port = "";
        }
        int qIdx = pathPart.indexOf('?');
        if (qIdx != -1) {
            pathPart = pathPart.substring(0, qIdx).replace("\"", "").replace("%22", "") + pathPart.substring(qIdx);
        } else {
            pathPart = pathPart.replace("\"", "").replace("%22", "");
        }
        res.path = pathPart.isEmpty() ? "/" : pathPart;
        return res;
    }

    private static String escapeXml(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&':  sb.append("&amp;"); break;
                case '<':  sb.append("&lt;"); break;
                case '>':  sb.append("&gt;"); break;
                case '"':  sb.append("&quot;"); break;
                case '\'': sb.append("&apos;"); break;
                default:   sb.append(c); break;
            }
        }
        return sb.toString();
    }
}
