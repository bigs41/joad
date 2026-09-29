package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public class TestStep {
    private String id = UUID.randomUUID().toString();
    private String name = "New HTTP Step";
    private boolean enabled = true;
    private long delayMs = 0;
    private HttpRequestConfig request = new HttpRequestConfig();
    private List<VariableExtractor> extractors = new ArrayList<>();
    private List<StepAssertion> assertions = new ArrayList<>();
    private String postScript = "";

    public TestStep() {
    }

    public TestStep(String name, HttpMethod method, String url) {
        this.name = name;
        this.request = new HttpRequestConfig(method, url);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public long getDelayMs() {
        return delayMs;
    }

    public void setDelayMs(long delayMs) {
        this.delayMs = delayMs;
    }

    public HttpRequestConfig getRequest() {
        return request;
    }

    public void setRequest(HttpRequestConfig request) {
        this.request = request;
    }

    public List<VariableExtractor> getExtractors() {
        return extractors;
    }

    public void setExtractors(List<VariableExtractor> extractors) {
        this.extractors = extractors;
    }

    public List<StepAssertion> getAssertions() {
        return assertions;
    }

    public void setAssertions(List<StepAssertion> assertions) {
        this.assertions = assertions;
    }

    public String getPostScript() {
        return postScript;
    }

    public void setPostScript(String postScript) {
        this.postScript = postScript;
    }

    @Override
    public String toString() {
        return name + " (" + (request != null ? request.getMethod() : "REQ") + ")";
    }
}
