package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class StepAssertion {
    public enum Type {
        STATUS_CODE,
        RESPONSE_BODY_CONTAINS,
        RESPONSE_TIME_LT,
        JSON_PATH_EXISTS
    }

    private boolean enabled = true;
    private Type type = Type.STATUS_CODE;
    private String expectedValue = "200";
    private String description = "";

    public StepAssertion() {
    }

    public StepAssertion(Type type, String expectedValue) {
        this.type = type;
        this.expectedValue = expectedValue;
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

    public String getExpectedValue() {
        return expectedValue;
    }

    public void setExpectedValue(String expectedValue) {
        this.expectedValue = expectedValue;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
