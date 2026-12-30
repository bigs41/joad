package com.loadtest.jmeter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loadtest.metrics.LiveMetricsCollector;
import com.loadtest.metrics.SampleResultRecord;
import com.loadtest.model.ConditionRule;
import com.loadtest.model.HttpMethod;
import com.loadtest.model.Project;
import com.loadtest.model.TestCase;
import com.loadtest.model.TestModule;
import com.loadtest.model.TestStep;
import org.apache.jmeter.engine.StandardJMeterEngine;
import org.apache.jmeter.protocol.http.sampler.HTTPSamplerProxy;
import org.apache.jmeter.sampler.DebugSampler;
import org.apache.jorphan.collections.HashTree;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import java.io.StringReader;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class JMeterConditionPlanTest {
    private static final String LABEL_PREFIX = "[Module > Case] ";

    @BeforeAll
    static void initializeJMeter() {
        JMeterEngineManager.ensureInitialized();
    }

    @Test
    void embeddedPlanEvaluatesOnEntryAndPreservesSampleLabelsAndOrder() throws Exception {
        Project project = project();
        project.getVuserConfig().setLoopCount(2);
        var collector = new LiveMetricsCollector();
        HashTree tree = new JMeterEngineManager().buildTestPlanTree(project, collector);
        replaceHttpWithDebugSamplers(tree);

        var engine = new StandardJMeterEngine();
        engine.configure(tree);
        engine.runTest();
        try {
            engine.awaitTermination(Duration.ofSeconds(15));
        } finally {
            if (engine.isActive()) engine.stopTest(true);
        }

        assertEquals(List.of("setup", "flip", "nested request", "last in branch", "after", "setup", "after")
                        .stream().map(name -> LABEL_PREFIX + name).toList(),
                collector.getRecentRecords().stream().map(SampleResultRecord::getSampleLabel).toList());
    }

    @Test
    void exportedPlanPreservesNativeControllerPropertiesAndBranchStructure() throws Exception {
        Project project = project();
        String xml = JMeterPlanXmlGenerator.generateJmxXml(project);
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        var xpath = XPathFactory.newInstance().newXPath();
        String outer = "//IfController[contains(@testname, 'outer')]";
        String branch = outer + "/following-sibling::*[1][self::hashTree]";
        String nested = branch + "/IfController[contains(@testname, 'nested')]";
        String nestedRequest = nested + "/following-sibling::*[1][self::hashTree]/hashTree/HTTPSamplerProxy";

        assertEquals("4", xpath.evaluate("count(//IfController)", doc));
        assertEquals("0", xpath.evaluate("count(//*[contains(@testname, 'disabled')])", doc));
        assertEquals("IfControllerPanel", xpath.evaluate(outer + "/@guiclass", doc));
        assertEquals("true", xpath.evaluate(outer + "/boolProp[@name='IfController.useExpression']", doc));
        assertEquals("false", xpath.evaluate(outer + "/boolProp[@name='IfController.evaluateAll']", doc));
        TestStep outerStep = project.getModules().get(0).getTestCases().get(0).getSteps().get(1);
        assertEquals(JMeterCondition.expression(outerStep.getCondition()),
                xpath.evaluate(outer + "/stringProp[@name='IfController.condition']", doc));
        assertEquals(LABEL_PREFIX + "nested request", xpath.evaluate(nestedRequest + "/@testname", doc));
        assertEquals("0", xpath.evaluate("count(//HTTPSamplerProxy[contains(@testname, 'outer')])", doc));
    }

    @Test
    void projectJsonRoundTripPreservesConditionsAndLegacyApiSteps() throws Exception {
        var mapper = new ObjectMapper();
        TestStep condition = TestStep.newCondition();
        condition.getCondition().getRules().get(0).setLeft("{{ticket_status}}");
        condition.getCondition().getRules().get(0).setRight("200");
        ConditionRule next = new ConditionRule();
        next.setJoin(ConditionRule.Join.OR);
        next.setOperator(ConditionRule.Operator.GE);
        next.setLeft("${count}");
        next.setRight("1");
        condition.getCondition().getRules().add(next);
        condition.getCondition().getSteps().add(new TestStep("Check in", HttpMethod.POST, "/check-in"));

        var copy = mapper.readValue(mapper.writeValueAsBytes(condition), TestStep.class);
        assertNull(copy.getRequest());
        assertEquals("{{ticket_status}}", copy.getCondition().getRules().get(0).getLeft());
        assertEquals(ConditionRule.Join.OR, copy.getCondition().getRules().get(1).getJoin());
        assertEquals(ConditionRule.Operator.GE, copy.getCondition().getRules().get(1).getOperator());
        var child = copy.getCondition().getSteps().get(0);
        assertEquals(HttpMethod.POST, child.getRequest().getMethod());
        assertNull(child.getCondition());
        assertNull(mapper.readValue("{\"name\":\"Legacy API\"}", TestStep.class).getCondition());
    }

    private static Project project() throws Exception {
        TestStep outer = new ObjectMapper().readValue("""
                {
                  "name": "outer", "request": null,
                  "condition": {
                    "rules": [{"left":"${gate}","operator":"EQ","right":"open","join":"AND"}],
                    "steps": [
                      {"name":"flip","postScript":"vars.put('gate', 'closed')"},
                      {"name":"nested","condition": {
                        "rules": [{"left":"{{gate}}","operator":"EQ","right":"closed","join":"AND"}],
                        "steps": [{"name":"nested request"}]
                      }},
                      {"name":"last in branch"},
                      {"name":"disabled branch","enabled":false,"condition": {
                        "rules": [{"left":"a","operator":"EQ","right":"a","join":"AND"}],
                        "steps": [{"name":"disabled descendant"}]
                      }},
                      {"name":"disabled request","enabled":false}
                    ]
                  }
                }
                """, TestStep.class);
        TestStep falseBranch = new ObjectMapper().readValue("""
                {"name":"false branch","condition": {
                  "rules": [{"left":"{{missing}}","operator":"NE","right":"x","join":"AND"}],
                  "steps": [{"name":"false request"}]
                }}
                """, TestStep.class);
        TestStep empty = new ObjectMapper().readValue("""
                {"name":"empty rules","condition":{"rules":[],"steps":[{"name":"empty request"}]}}
                """, TestStep.class);
        TestStep setup = new TestStep("setup", HttpMethod.GET, "/setup");
        setup.setPostScript("if (vars.get('gate') == null) vars.put('gate', 'open')");
        TestCase testCase = new TestCase("Case", "");
        testCase.getSteps().addAll(List.of(setup, outer, falseBranch, empty, new TestStep("after", HttpMethod.GET, "/after")));
        TestModule module = new TestModule("Module", "");
        module.getTestCases().add(testCase);
        Project project = new Project();
        project.getModules().add(module);
        project.getVuserConfig().setThreadCount(1);
        project.getVuserConfig().setRampUpSeconds(0);
        project.getVuserConfig().setUseCsvData(false);
        return project;
    }

    private static void replaceHttpWithDebugSamplers(HashTree tree) {
        for (Object node : tree.getArray()) {
            if (node instanceof HTTPSamplerProxy http) {
                DebugSampler sampler = new DebugSampler();
                sampler.setName(http.getName());
                tree.replaceKey(http, sampler);
            } else {
                replaceHttpWithDebugSamplers(tree.getTree(node));
            }
        }
    }
}
