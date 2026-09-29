package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class VariableExtractor {
    public enum Type {
        JSON_PATH,
        REGEX
    }

    private boolean enabled = true;
    private Type type = Type.JSON_PATH;
    private String variableName = "token";
    private String expression = "$.token";
    private String defaultValue = "";

    public VariableExtractor() {
    }

    public VariableExtractor(String variableName, String expression) {
        this.variableName = variableName;
        this.expression = expression;
        this.type = Type.JSON_PATH;
        this.enabled = true;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Type getType() {
        return type;
    }

    public void setType(Type type) {
        this.type = type;
    }

    public String getVariableName() {
        return variableName;
    }

    public void setVariableName(String variableName) {
        this.variableName = variableName;
    }

    public String getExpression() {
        return expression;
    }

    public void setExpression(String expression) {
        this.expression = expression;
    }

    public String getDefaultValue() {
        return defaultValue;
    }

    public void setDefaultValue(String defaultValue) {
        this.defaultValue = defaultValue;
    }
}
