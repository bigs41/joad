package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class CaseRunConfig {
    public static final String TAB_FUNCTIONAL = "FUNCTIONAL";
    public static final String TAB_PERFORMANCE = "PERFORMANCE";

    public static final String PROFILE_FIXED = "Fixed";
    public static final String PROFILE_RAMP_UP = "Ramp-up";
    public static final String PROFILE_SPIKE = "Spike";
    public static final String PROFILE_LOOPS = "Fixed Loops";

    private String activeRunTab = TAB_PERFORMANCE;
    private String environmentName = "";
    private String testDataId = "";
    private boolean recycleOnEof = true;

    // Functional Mode settings (Screenshot 2)
    private int functionalLoops = 1;
    private int intervalMs = 0;
    private boolean sandboxMode = false;
    private boolean continueOnError = true;

    // Performance Mode settings (Screenshot 1)
    private String loadProfile = PROFILE_FIXED;
    private int virtualUsers = 5;
    private int durationMinutes = 1;
    private int rampUpSeconds = 10;
    private int performanceLoops = 10;

    public CaseRunConfig() {
    }

    public String getActiveRunTab() {
        return activeRunTab == null || activeRunTab.isBlank() ? TAB_PERFORMANCE : activeRunTab;
    }

    public void setActiveRunTab(String activeRunTab) {
        this.activeRunTab = activeRunTab;
    }

    public String getEnvironmentName() {
        return environmentName == null ? "" : environmentName;
    }

    public void setEnvironmentName(String environmentName) {
        this.environmentName = environmentName;
    }

    public String getTestDataId() {
        return testDataId == null ? "" : testDataId;
    }

    public void setTestDataId(String testDataId) {
        this.testDataId = testDataId;
    }

    public boolean isRecycleOnEof() {
        return recycleOnEof;
    }

    public void setRecycleOnEof(boolean recycleOnEof) {
        this.recycleOnEof = recycleOnEof;
    }

    public int getFunctionalLoops() {
        return Math.max(1, functionalLoops);
    }

    public void setFunctionalLoops(int functionalLoops) {
        this.functionalLoops = Math.max(1, functionalLoops);
    }

    public int getIntervalMs() {
        return Math.max(0, intervalMs);
    }

    public void setIntervalMs(int intervalMs) {
        this.intervalMs = Math.max(0, intervalMs);
    }

    public boolean isSandboxMode() {
        return sandboxMode;
    }

    public void setSandboxMode(boolean sandboxMode) {
        this.sandboxMode = sandboxMode;
    }

    public boolean isContinueOnError() {
        return continueOnError;
    }

    public void setContinueOnError(boolean continueOnError) {
        this.continueOnError = continueOnError;
    }

    public String getLoadProfile() {
        return loadProfile == null || loadProfile.isBlank() ? PROFILE_FIXED : loadProfile;
    }

    public void setLoadProfile(String loadProfile) {
        this.loadProfile = loadProfile;
    }

    public int getVirtualUsers() {
        return Math.max(1, virtualUsers);
    }

    public void setVirtualUsers(int virtualUsers) {
        this.virtualUsers = Math.max(1, virtualUsers);
    }

    public int getDurationMinutes() {
        return Math.max(1, durationMinutes);
    }

    public void setDurationMinutes(int durationMinutes) {
        this.durationMinutes = Math.max(1, durationMinutes);
    }

    public int getRampUpSeconds() {
        return Math.max(0, rampUpSeconds);
    }

    public void setRampUpSeconds(int rampUpSeconds) {
        this.rampUpSeconds = Math.max(0, rampUpSeconds);
    }

    public int getPerformanceLoops() {
        return Math.max(1, performanceLoops);
    }

    public void setPerformanceLoops(int performanceLoops) {
        this.performanceLoops = Math.max(1, performanceLoops);
    }

    public int resolveEffectiveRampUpSeconds() {
        String p = getLoadProfile();
        int totalSec = getDurationMinutes() * 60;
        if (PROFILE_RAMP_UP.equalsIgnoreCase(p)) {
            return rampUpSeconds > 0 ? Math.min(rampUpSeconds, totalSec) : Math.max(5, totalSec / 3);
        } else if (PROFILE_SPIKE.equalsIgnoreCase(p)) {
            return Math.min(2, totalSec);
        }
        return 0; // Fixed starts all VUs immediately (flat line like Screenshot 1)
    }
}
