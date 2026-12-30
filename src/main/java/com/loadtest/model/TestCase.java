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
    private List<String> tags = new ArrayList<>();
    private List<TestStep> steps = new ArrayList<>();
    private List<CaseTestDataSet> testDataSets = new ArrayList<>();
    private CaseRunConfig runConfig = new CaseRunConfig();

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
        if (id == null || id.isBlank()) id = UUID.randomUUID().toString();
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

    public List<String> getTags() {
        if (tags == null) tags = new ArrayList<>();
        return tags;
    }

    public void setTags(List<String> tags) {
        this.tags = tags != null ? tags : new ArrayList<>();
    }

    public List<TestStep> getSteps() {
        if (steps == null) steps = new ArrayList<>();
        return steps;
    }

    public void setSteps(List<TestStep> steps) {
        this.steps = steps != null ? steps : new ArrayList<>();
    }

    public List<CaseTestDataSet> getTestDataSets() {
        if (testDataSets == null) testDataSets = new ArrayList<>();
        return testDataSets;
    }

    public void setTestDataSets(List<CaseTestDataSet> testDataSets) {
        this.testDataSets = testDataSets != null ? testDataSets : new ArrayList<>();
    }

    public CaseRunConfig getRunConfig() {
        if (runConfig == null) runConfig = new CaseRunConfig();
        return runConfig;
    }

    public void setRunConfig(CaseRunConfig runConfig) {
        this.runConfig = runConfig != null ? runConfig : new CaseRunConfig();
    }

    public CaseTestDataSet findTestDataById(String dataId) {
        if (dataId == null || dataId.isBlank()) return null;
        for (CaseTestDataSet ds : getTestDataSets()) {
            if (dataId.equals(ds.getId())) return ds;
        }
        return null;
    }

    @Override
    public String toString() {
        return name;
    }
}
