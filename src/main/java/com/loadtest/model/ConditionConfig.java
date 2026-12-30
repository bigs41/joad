package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class ConditionConfig {
    private List<ConditionRule> rules = new ArrayList<>();
    private List<TestStep> steps = new ArrayList<>();

    public List<ConditionRule> getRules() { return rules; }

    @JsonSetter(nulls = Nulls.SKIP, contentNulls = Nulls.SKIP)
    public void setRules(List<ConditionRule> rules) { this.rules = rules; }

    public List<TestStep> getSteps() { return steps; }

    @JsonSetter(nulls = Nulls.SKIP, contentNulls = Nulls.SKIP)
    public void setSteps(List<TestStep> steps) { this.steps = steps; }
}
