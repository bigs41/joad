package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class KeyValuePair {
    private boolean enabled = true;
    private String key = "";
    private String value = "";
    private String description = "";

    public KeyValuePair() {
    }

    public KeyValuePair(String key, String value) {
        this.key = key;
        this.value = value;
        this.enabled = true;
    }

    public KeyValuePair(boolean enabled, String key, String value) {
        this.enabled = enabled;
        this.key = key;
        this.value = value;
    }

    public KeyValuePair(boolean enabled, String key, String value, String description) {
        this.enabled = enabled;
        this.key = key;
        this.value = value;
        this.description = description != null ? description : "";
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
