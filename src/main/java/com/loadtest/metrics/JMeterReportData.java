package com.loadtest.metrics;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class JMeterReportData {
    private String reportTitle = "Apache JMeter Dashboard Report";
    private String reportSource = "Live Test Execution";
    private File htmlReportFile;

    private final List<JMeterSummaryRow> rows = new ArrayList<>();
    private JMeterSummaryRow totalRow;
    private final List<JMeterErrorItem> errorItems = new ArrayList<>();

    // APDEX
    private double apdexScore = 1.0;
    private long apdexT = 500;
    private long apdexF = 1500;
    private String apdexRating = "EXCELLENT";

    // Summary Executions
    private long totalSamples = 0;
    private long totalPass = 0;
    private long totalFail = 0;
    private double passPct = 100.0;
    private double failPct = 0.0;

    // Throughput & Network
    private double overallTps = 0.0;
    private double avgLatency = 0.0;
    private double receivedKBps = 0.0;
    private double sentKBps = 0.0;

    // Charts matching JMeter HTML Report:
    // 1. Over Time: Response Times Over Time (OverTime.html#responseTimesOverTime)
    private final List<JMeterChartSeries> responseTimesOverTimeSeries = new ArrayList<>();

    // 2. Throughput: Transactions Per Second (Throughput.html)
    private final List<JMeterChartSeries> throughputSeries = new ArrayList<>();
    private final List<JMeterChartSeries> totalTpsSeries = new ArrayList<>();

    // 3. Response Times: Response Time Percentiles (ResponseTimes.html#responseTimePercentiles)
    private final List<JMeterChartSeries> responseTimePercentilesSeries = new ArrayList<>();

    // 4. Response Times: Overview / Synthetic Distribution (ResponseTimes.html#syntheticResponseTimeDistribution)
    private final List<JMeterDistributionItem> responseTimeDistribution = new ArrayList<>();

    public JMeterReportData() {}

    public String getReportTitle() { return reportTitle; }
    public void setReportTitle(String reportTitle) { this.reportTitle = reportTitle; }

    public String getReportSource() { return reportSource; }
    public void setReportSource(String reportSource) { this.reportSource = reportSource; }

    public File getHtmlReportFile() { return htmlReportFile; }
    public void setHtmlReportFile(File htmlReportFile) { this.htmlReportFile = htmlReportFile; }

    public List<JMeterSummaryRow> getRows() { return rows; }

    public JMeterSummaryRow getTotalRow() { return totalRow; }
    public void setTotalRow(JMeterSummaryRow totalRow) { this.totalRow = totalRow; }

    public List<JMeterErrorItem> getErrorItems() { return errorItems; }

    public double getApdexScore() { return apdexScore; }
    public void setApdexScore(double apdexScore) {
        this.apdexScore = apdexScore;
        if (apdexScore >= 0.94) {
            this.apdexRating = "EXCELLENT";
        } else if (apdexScore >= 0.85) {
            this.apdexRating = "GOOD";
        } else if (apdexScore >= 0.70) {
            this.apdexRating = "FAIR";
        } else {
            this.apdexRating = "POOR";
        }
    }

    public long getApdexT() { return apdexT; }
    public void setApdexT(long apdexT) { this.apdexT = apdexT; }

    public long getApdexF() { return apdexF; }
    public void setApdexF(long apdexF) { this.apdexF = apdexF; }

    public String getApdexRating() { return apdexRating; }
    public void setApdexRating(String apdexRating) { this.apdexRating = apdexRating; }

    public long getTotalSamples() { return totalSamples; }
    public void setTotalSamples(long totalSamples) { this.totalSamples = totalSamples; }

    public long getTotalPass() { return totalPass; }
    public void setTotalPass(long totalPass) { this.totalPass = totalPass; }

    public long getTotalFail() { return totalFail; }
    public void setTotalFail(long totalFail) { this.totalFail = totalFail; }

    public double getPassPct() { return passPct; }
    public void setPassPct(double passPct) { this.passPct = passPct; }

    public double getFailPct() { return failPct; }
    public void setFailPct(double failPct) { this.failPct = failPct; }

    public double getOverallTps() { return overallTps; }
    public void setOverallTps(double overallTps) { this.overallTps = overallTps; }

    public double getAvgLatency() { return avgLatency; }
    public void setAvgLatency(double avgLatency) { this.avgLatency = avgLatency; }

    public double getReceivedKBps() { return receivedKBps; }
    public void setReceivedKBps(double receivedKBps) { this.receivedKBps = receivedKBps; }

    public double getSentKBps() { return sentKBps; }
    public void setSentKBps(double sentKBps) { this.sentKBps = sentKBps; }

    public List<JMeterChartSeries> getResponseTimesOverTimeSeries() { return responseTimesOverTimeSeries; }
    public List<JMeterChartSeries> getThroughputSeries() { return throughputSeries; }
    public List<JMeterChartSeries> getTotalTpsSeries() { return totalTpsSeries; }
    public List<JMeterChartSeries> getResponseTimePercentilesSeries() { return responseTimePercentilesSeries; }
    public List<JMeterDistributionItem> getResponseTimeDistribution() { return responseTimeDistribution; }
}