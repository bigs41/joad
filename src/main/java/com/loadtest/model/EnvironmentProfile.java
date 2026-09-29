package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class EnvironmentProfile {
    private String name = "Default";
    private String baseUrl = "http://localhost:3333";
    private List<KeyValuePair> variables = new ArrayList<>();

    public EnvironmentProfile() {
    }

    public EnvironmentProfile(String name, String baseUrl) {
        this.name = name;
        this.baseUrl = baseUrl;
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public List<KeyValuePair> getVariables() { return variables; }
    public void setVariables(List<KeyValuePair> variables) { this.variables = variables; }

    @Override
    public String toString() {
        return name + "  —  " + baseUrl;
    }
}
