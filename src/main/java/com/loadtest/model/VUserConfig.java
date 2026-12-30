package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class VUserConfig {
    private int threadCount = 10;
    private int rampUpSeconds = 5;
    private int loopCount = 1;
    private boolean durationBased = false;
    private int durationSeconds = 60;
    private String testMode = "0 Custom";
    private boolean continueOnError = true;
    private int intervalMs = 0;

    // CSV Data Set Configuration
    private boolean useCsvData = false;
    private String csvFilePath = "";
    private String csvVariableNames = "";
    private String csvDelimiter = ",";
    private boolean recycleOnEOF = true;
    private boolean stopThreadOnEOF = false;
    private String sharingMode = "shareMode.all";

    public VUserConfig() {
    }

    public int getThreadCount() {
        return threadCount;
    }

    public void setThreadCount(int threadCount) {
        this.threadCount = Math.max(1, threadCount);
    }

    public int getRampUpSeconds() {
        return rampUpSeconds;
    }

    public void setRampUpSeconds(int rampUpSeconds) {
        this.rampUpSeconds = Math.max(0, rampUpSeconds);
    }

    public int getLoopCount() {
        return loopCount;
    }

    public void setLoopCount(int loopCount) {
        this.loopCount = loopCount;
    }

    public boolean isDurationBased() {
        return durationBased;
    }

    public void setDurationBased(boolean durationBased) {
        this.durationBased = durationBased;
    }

    public int getDurationSeconds() {
        return durationSeconds;
    }

    public void setDurationSeconds(int durationSeconds) {
        this.durationSeconds = Math.max(1, durationSeconds);
    }

    public String getTestMode() {
        return testMode != null ? testMode : "0 Custom";
    }

    public void setTestMode(String testMode) {
        this.testMode = testMode;
    }

    public boolean isContinueOnError() {
        return continueOnError;
    }

    public void setContinueOnError(boolean continueOnError) {
        this.continueOnError = continueOnError;
    }

    public int getIntervalMs() {
        return Math.max(0, intervalMs);
    }

    public void setIntervalMs(int intervalMs) {
        this.intervalMs = Math.max(0, intervalMs);
    }

    public boolean isUseCsvData() {
        return useCsvData;
    }

    public void setUseCsvData(boolean useCsvData) {
        this.useCsvData = useCsvData;
    }

    public String getCsvFilePath() {
        return csvFilePath;
    }

    public void setCsvFilePath(String csvFilePath) {
        this.csvFilePath = csvFilePath;
    }

    public String getCsvVariableNames() {
        return csvVariableNames;
    }

    public void setCsvVariableNames(String csvVariableNames) {
        this.csvVariableNames = csvVariableNames;
    }

    public String getCsvDelimiter() {
        return csvDelimiter != null && !csvDelimiter.isEmpty() ? csvDelimiter : ",";
    }

    public void setCsvDelimiter(String csvDelimiter) {
        this.csvDelimiter = csvDelimiter;
    }

    public boolean isRecycleOnEOF() {
        return recycleOnEOF;
    }

    public void setRecycleOnEOF(boolean recycleOnEOF) {
        this.recycleOnEOF = recycleOnEOF;
    }

    public boolean isStopThreadOnEOF() {
        return stopThreadOnEOF;
    }

    public void setStopThreadOnEOF(boolean stopThreadOnEOF) {
        this.stopThreadOnEOF = stopThreadOnEOF;
    }

    public String getSharingMode() {
        return sharingMode;
    }

    public void setSharingMode(String sharingMode) {
        this.sharingMode = sharingMode;
    }
}
