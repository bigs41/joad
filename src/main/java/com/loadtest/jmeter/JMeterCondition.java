package com.loadtest.jmeter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.loadtest.model.ConditionConfig;
import com.loadtest.model.ConditionRule;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Builds a native JMeter expression that can also run in a standalone JMX. */
final class JMeterCondition {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String SCRIPT = """
            def rules = new groovy.json.JsonSlurper().parseText(new String(
                java.util.Base64.getDecoder().decode('%s'), java.nio.charset.StandardCharsets.UTF_8))
            def references = ~/\\{\\{([^{}]+)\\}\\}|\\$\\{([^{}]+)\\}/
            def resolve = { String operand ->
                if (operand == null) return null
                def matcher = references.matcher(operand)
                def resolved = new StringBuffer()
                while (matcher.find()) {
                    def name = (matcher.group(1) ?: matcher.group(2)).trim()
                    def value = vars.get(name)
                    if (value == null) return null
                    matcher.appendReplacement(resolved, java.util.regex.Matcher.quoteReplacement(value))
                }
                matcher.appendTail(resolved).toString()
            }
            def matches = { rule ->
                def left = resolve(rule.left)
                def right = resolve(rule.right)
                if (left == null || right == null) return false
                switch (rule.operator) {
                    case 'EQ': return left.equals(right)
                    case 'NE': return !left.equals(right)
                    case 'CONTAINS': return left.contains(right)
                    case 'NOT_CONTAINS': return !left.contains(right)
                }
                try {
                    int order = new BigDecimal(left.trim()).compareTo(new BigDecimal(right.trim()))
                    switch (rule.operator) {
                        case 'GT': return order > 0
                        case 'GE': return order >= 0
                        case 'LT': return order < 0
                        case 'LE': return order <= 0
                    }
                } catch (NumberFormatException ignored) {
                    return false
                }
                return false
            }
            boolean result = false
            boolean first = true
            for (rule in rules) {
                if (first) {
                    result = matches(rule)
                    first = false
                } else if (rule.join == 'OR') {
                    result = result || matches(rule)
                } else {
                    result = result && matches(rule)
                }
            }
            return result
            """;

    private JMeterCondition() {
    }

    static String expression(ConditionConfig condition) {
        if (condition.getRules() == null || condition.getRules().isEmpty()) return "false";

        List<Rule> rules = new ArrayList<>();
        for (ConditionRule rule : condition.getRules()) {
            rules.add(rule == null ? new Rule(null, null, null, null)
                    : new Rule(rule.getLeft(), rule.getRight(), enumName(rule.getOperator()), enumName(rule.getJoin())));
        }
        try {
            // Only base64 enters the script; variable values are resolved as data at execution time.
            String payload = Base64.getEncoder().encodeToString(MAPPER.writeValueAsBytes(rules));
            String script = SCRIPT.formatted(payload);
            // JMeter parses function arguments before evaluating the Groovy source.
            return "${__groovy(" + script.replace("\\", "\\\\").replace(",", "\\,") + ")}";
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Could not encode condition rules", e);
        }
    }

    private static String enumName(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private record Rule(String left, String right, String operator, String join) {
    }
}
