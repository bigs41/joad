package com.loadtest.metrics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class StepSummaryStat {
    private final String stepName;
    private String method = "";
    private String url = "";
    private long count = 0;
    private long failCount = 0;
    private long totalResponseTime = 0;
    private long minResponseTime = Long.MAX_VALUE;
    private long maxResponseTime = 0;
    private long totalBytes = 0;
    private final List<Long> responseTimes = new ArrayList<>();
    private long firstTimestamp = 0;
    private long lastTimestamp = 0;

    public StepSummaryStat(String stepName) {
        this.stepName = stepName;
    }

    public synchronized void recordSample(SampleResultRecord record) {
        count++;
        if (!record.isSuccess()) {
            failCount++;
        }
        if (this.method.isEmpty() && record.getMethod() != null) {
            this.method = record.getMethod();
        }
        if (this.url.isEmpty() && record.getUrl() != null) {
            this.url = record.getUrl();
        }
        long rt = record.getResponseTimeMs();
        totalResponseTime += rt;
        minResponseTime = Math.min(minResponseTime, rt);
        maxResponseTime = Math.max(maxResponseTime, rt);
        totalBytes += record.getBytes();
        responseTimes.add(rt);

        if (firstTimestamp == 0 || record.getTimestamp() < firstTimestamp) {
            firstTimestamp = record.getTimestamp();
        }
        if (record.getTimestamp() > lastTimestamp) {
            lastTimestamp = record.getTimestamp();
        }
    }

    public String getStepName() {
        return stepName;
    }

    public String getMethod() {
        return method;
    }

    public String getUrl() {
        return url;
    }

    public synchronized long getTotalBytes() {
        return totalBytes;
    }

    public synchronized long getCount() {
        return count;
    }

    public synchronized long getFailCount() {
        return failCount;
    }

    public synchronized double getErrorPercentage() {
        return count == 0 ? 0.0 : (double) failCount * 100.0 / count;
    }

    public synchronized double getAverageResponseTime() {
        return count == 0 ? 0.0 : (double) totalResponseTime / count;
    }

    public synchronized long getMinResponseTime() {
        return minResponseTime == Long.MAX_VALUE ? 0 : minResponseTime;
    }

    public synchronized long getMaxResponseTime() {
        return maxResponseTime;
    }

    public synchronized double getThroughput() {
        long duration = lastTimestamp - firstTimestamp;
        if (duration <= 0 || count == 0) {
            return count > 0 ? count : 0.0;
        }
        return (double) count / (duration / 1000.0);
    }

    public synchronized long getPercentile(double percentile) {
        if (responseTimes.isEmpty()) return 0;
        List<Long> sorted = new ArrayList<>(responseTimes);
        Collections.sort(sorted);
        int index = (int) Math.ceil((percentile / 100.0) * sorted.size()) - 1;
        index = Math.max(0, Math.min(index, sorted.size() - 1));
        return sorted.get(index);
    }

    public synchronized long getMedian() {
        return getPercentile(50.0);
    }

    public synchronized long getP90() {
        return getPercentile(90.0);
    }

    public synchronized long getP95() {
        return getPercentile(95.0);
    }

    public synchronized long getP99() {
        return getPercentile(99.0);
    }

    public synchronized double getReceivedKBytesPerSec() {
        long duration = lastTimestamp - firstTimestamp;
        if (duration <= 0 || totalBytes == 0) return 0.0;
        return ((double) totalBytes / 1024.0) / (duration / 1000.0);
    }

    public synchronized double getSentKBytesPerSec() {
        long duration = lastTimestamp - firstTimestamp;
        if (duration <= 0 || count == 0) return 0.0;
        // Approximation if request bytes not tracked separately
        return ((double) (count * 450L) / 1024.0) / (duration / 1000.0);
    }
}
