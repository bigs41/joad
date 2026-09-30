package com.loadtest.metrics;

public class JMeterSummaryRow {
    private String label;
    private long samples;
    private long fail;
    private double errorPct;
    private double average;
    private long min;
    private long max;
    private double median;
    private double p90;
    private double p95;
    private double p99;
    private double throughput;
    private double receivedKBps;
    private double sentKBps;
    private boolean isTotal;

    public JMeterSummaryRow() {}

    public JMeterSummaryRow(String label, long samples, long fail, double errorPct,
                            double average, long min, long max, double median,
                            double p90, double p95, double p99,
                            double throughput, double receivedKBps, double sentKBps,
                            boolean isTotal) {
        this.label = label;
        this.samples = samples;
        this.fail = fail;
        this.errorPct = errorPct;
        this.average = average;
        this.min = min;
        this.max = max;
        this.median = median;
        this.p90 = p90;
        this.p95 = p95;
        this.p99 = p99;
        this.throughput = throughput;
        this.receivedKBps = receivedKBps;
        this.sentKBps = sentKBps;
        this.isTotal = isTotal;
    }

    public String getLabel() { return label != null ? label : ""; }
    public void setLabel(String label) { this.label = label; }

    public long getSamples() { return samples; }
    public void setSamples(long samples) { this.samples = samples; }

    public long getFail() { return fail; }
    public void setFail(long fail) { this.fail = fail; }

    public double getErrorPct() { return errorPct; }
    public void setErrorPct(double errorPct) { this.errorPct = errorPct; }

    public double getAverage() { return average; }
    public void setAverage(double average) { this.average = average; }

    public long getMin() { return min; }
    public void setMin(long min) { this.min = min; }

    public long getMax() { return max; }
    public void setMax(long max) { this.max = max; }

    public double getMedian() { return median; }
    public void setMedian(double median) { this.median = median; }

    public double getP90() { return p90; }
    public void setP90(double p90) { this.p90 = p90; }

    public double getP95() { return p95; }
    public void setP95(double p95) { this.p95 = p95; }

    public double getP99() { return p99; }
    public void setP99(double p99) { this.p99 = p99; }

    public double getThroughput() { return throughput; }
    public void setThroughput(double throughput) { this.throughput = throughput; }

    public double getReceivedKBps() { return receivedKBps; }
    public void setReceivedKBps(double receivedKBps) { this.receivedKBps = receivedKBps; }

    public double getSentKBps() { return sentKBps; }
    public void setSentKBps(double sentKBps) { this.sentKBps = sentKBps; }

    public boolean isTotal() { return isTotal; }
    public void setTotal(boolean total) { isTotal = total; }

    public String getFormattedErrorPct() {
        return String.format("%.2f%%", errorPct);
    }

    public String getFormattedAverage() {
        return String.format("%.1f", average);
    }

    public String getFormattedMedian() {
        return String.format("%.1f", median);
    }

    public String getFormattedP90() {
        return String.format("%.1f", p90);
    }

    public String getFormattedP95() {
        return String.format("%.1f", p95);
    }

    public String getFormattedP99() {
        return String.format("%.1f", p99);
    }

    public String getFormattedThroughput() {
        return String.format("%.2f", throughput);
    }

    public String getFormattedReceivedKBps() {
        return String.format("%.2f", receivedKBps);
    }

    public String getFormattedSentKBps() {
        return String.format("%.2f", sentKBps);
    }
}
