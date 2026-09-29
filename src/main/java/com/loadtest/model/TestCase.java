package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public class TestCase {
    private String id = UUID.randomUUID().toString();
    private String name = "New Test Case";
    private String description = "";
    private boolean enabled = true;
    private List<TestStep> steps = new ArrayList<>();

    public TestCase() {
    }

    public TestCase(String name) {
        this.name = name;
    }

    public TestCase(String name, String description) {
        this.name = name;
        this.description = description;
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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<TestStep> getSteps() {
        return steps;
    }

    public void setSteps(List<TestStep> steps) {
        this.steps = steps;
    }

    @Override
    public String toString() {
        return name + " (" + steps.size() + " steps)";
    }
}
