package com.loadtest.metrics;

public class JMeterErrorItem {
    private String errorType;
    private long count;
    private double pctInErrors;
    private double pctInAll;

    public JMeterErrorItem() {}

    public JMeterErrorItem(String errorType, long count, double pctInErrors, double pctInAll) {
        this.errorType = errorType;
        this.count = count;
        this.pctInErrors = pctInErrors;
        this.pctInAll = pctInAll;
    }

    public String getErrorType() { return errorType != null ? errorType : ""; }
    public void setErrorType(String errorType) { this.errorType = errorType; }

    public long getCount() { return count; }
    public void setCount(long count) { this.count = count; }

    public double getPctInErrors() { return pctInErrors; }
    public void setPctInErrors(double pctInErrors) { this.pctInErrors = pctInErrors; }

    public double getPctInAll() { return pctInAll; }
    public void setPctInAll(double pctInAll) { this.pctInAll = pctInAll; }

    public String getFormattedPctInErrors() { return String.format("%.2f%%", pctInErrors); }
    public String getFormattedPctInAll() { return String.format("%.2f%%", pctInAll); }
}
