package com.loadtest.jmeter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.loadtest.model.ConditionConfig;
import org.apache.jmeter.engine.util.CompoundVariable;
import org.apache.jmeter.threads.JMeterContextService;
import org.apache.jmeter.threads.JMeterVariables;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JMeterConditionTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @BeforeAll
    static void initializeJMeter() {
        JMeterEngineManager.ensureInitialized();
    }

    @ParameterizedTest
    @CsvSource({
            "EQ,01,1,false", "EQ,word,WORD,false", "NE,01,1,true",
            "GT,10,2,true", "GE,2.0,2,true", "LT,-10,-2,true", "LE,2,2.00,true",
            "GT,2,10,false", "GE,1,2,false", "LT,10,2,false", "LE,2.1,2,false",
            "LT,apple,banana,false", "CONTAINS,foobar,oba,true", "NOT_CONTAINS,foobar,oba,false",
            "CONTAINS,foobar,OBA,false", "NOT_CONTAINS,foobar,OBA,true"
    })
    void comparesUsingTheSelectedOperator(String operator, String left, String right, boolean expected) {
        assertEquals(expected, evaluate(Map.of(), rule(left, operator, right, "AND")));
    }

    @Test
    void foldsRulesFromLeftToRightAndTreatsMissingOperandsAsFalse() {
        assertFalse(evaluate(Map.of(), rule("yes", "EQ", "yes", "OR"),
                rule("no", "EQ", "yes", "OR"), rule("no", "EQ", "yes", "AND")));
        assertTrue(evaluate(Map.of(), rule("x${missing}", "NE", "literal", "AND"),
                rule("yes", "EQ", "yes", "OR")));
        assertFalse(evaluate(Map.of(), rule("literal", "NOT_CONTAINS", "{{missing}}", "AND")));
        assertFalse(evaluate(Map.of()));
        assertFalse(evaluate(Map.of(), Map.of()));
        assertFalse(evaluate(Map.of(), Map.of("left", "a", "operator", "CONTAINS")));
    }

    @Test
    void handlesEmbeddedReferencesAndTreatsResolvedValuesAsLiteralData() {
        String value = "é'\"\\,$9)}\n${unchanged}";
        Map<String, String> vars = Map.of("payload", value, "suffix", "&<end>", "unchanged", "other");
        Map<String, String> rule = rule("pre-{{ payload }}-${suffix}", "EQ", "${expected}", "AND");
        assertTrue(evaluate(Map.of("payload", value, "suffix", "&<end>", "unchanged", "other",
                "expected", "pre-" + value + "-&<end>"), rule));
        assertTrue(evaluate(vars, rule("${payload}", "CONTAINS", "'\"\\,$9)}\n", "AND")));
        assertFalse(evaluate(vars, rule("${payload}", "CONTAINS", "other", "AND")));
        assertTrue(evaluate(Map.of("empty", ""), rule("{{empty}}", "EQ", "", "AND")));
        assertFalse(evaluate(Map.of(), rule(" x ", "EQ", "x", "AND")));
    }

    private static Map<String, String> rule(String left, String operator, String right, String join) {
        return Map.of("left", left, "operator", operator, "right", right, "join", join);
    }

    @SafeVarargs
    private static boolean evaluate(Map<String, String> values, Map<String, String>... rules) {
        ConditionConfig condition = MAPPER.convertValue(Map.of("rules", List.of(rules)), ConditionConfig.class);
        var context = JMeterContextService.getContext();
        JMeterVariables previous = context.getVariables();
        JMeterVariables variables = new JMeterVariables();
        values.forEach(variables::put);
        context.setVariables(variables);
        try {
            String result = new CompoundVariable(JMeterCondition.expression(condition)).execute();
            assertTrue("true".equals(result) || "false".equals(result), () -> "Unexpected expression result: " + result);
            return Boolean.parseBoolean(result);
        } finally {
            context.setVariables(previous);
        }
    }
}
