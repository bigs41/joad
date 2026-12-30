package com.loadtest.metrics;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public class LiveMetricsCollector {
    private final List<SampleResultRecord> recentRecords = new CopyOnWriteArrayList<>();
    private final Map<String, StepSummaryStat> stepStats = new ConcurrentHashMap<>();
    private final List<Consumer<LiveMetricsSnapshot>> snapshotListeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<SampleResultRecord>> recordListeners = new CopyOnWriteArrayList<>();

    // Timeline buckets (1-second granularity) for charts
    private final Map<Long, SecondBucket> secondBuckets = new ConcurrentSkipListMap<>();
    private final List<Long> allLatencies = new ArrayList<>();

    private long startTime = 0;
    private long endTime = 0;
    private long totalRequests = 0;
    private long totalErrors = 0;
    private long totalLatency = 0;
    private long totalBytes = 0;
    private int activeThreads = 0;

    // For TPS sliding window (last 3 seconds)
    private final Deque<Long> requestTimestamps = new ArrayDeque<>();

    public synchronized void reset() {
        recentRecords.clear();
        stepStats.clear();
        requestTimestamps.clear();
        secondBuckets.clear();
        allLatencies.clear();
        startTime = System.currentTimeMillis();
        endTime = 0;
        totalRequests = 0;
        totalErrors = 0;
        totalLatency = 0;
        totalBytes = 0;
        activeThreads = 0;
    }

    public synchronized void updateActiveThreads(int threads) {
        this.activeThreads = threads;
    }

    public synchronized void addSample(SampleResultRecord record) {
        if (startTime == 0) {
            startTime = record.getTimestamp();
        }

        totalRequests++;
        if (!record.isSuccess()) {
            totalErrors++;
        }
        totalLatency += record.getResponseTimeMs();
        totalBytes += Math.max(0, record.getBytes());

        // Timeline bucket for charts
        long sec = record.getTimestamp() / 1000;
        secondBuckets.computeIfAbsent(sec, SecondBucket::new).addSample(record);
        secondBuckets.get(sec).maxActiveThreads = Math.max(secondBuckets.get(sec).maxActiveThreads, activeThreads);
        if (allLatencies.size() < 100000) {
            allLatencies.add(record.getResponseTimeMs());
        }

        // Add to sliding window for TPS
        long now = System.currentTimeMillis();
        requestTimestamps.addLast(now);
        while (!requestTimestamps.isEmpty() && now - requestTimestamps.peekFirst() > 3000) {
            requestTimestamps.pollFirst();
        }

        // Complete request details are spooled by the listener; RAM holds only a small live window.
        if (recentRecords.size() >= 500) {
            recentRecords.remove(0);
        }
        recentRecords.add(record);

        // Update step-specific summary
        stepStats.computeIfAbsent(record.getSampleLabel(), StepSummaryStat::new).recordSample(record);

        // Notify record listeners
        for (Consumer<SampleResultRecord> listener : recordListeners) {
            listener.accept(record);
        }

        // Emit snapshot
        LiveMetricsSnapshot snapshot = getSnapshot();
        for (Consumer<LiveMetricsSnapshot> listener : snapshotListeners) {
            listener.accept(snapshot);
        }
    }

    public synchronized LiveMetricsSnapshot getSnapshot() {
        double errorRate = totalRequests == 0 ? 0.0 : (double) totalErrors * 100.0 / totalRequests;
        double avgLatency = totalRequests == 0 ? 0.0 : (double) totalLatency / totalRequests;

        long now = System.currentTimeMillis();
        while (!requestTimestamps.isEmpty() && now - requestTimestamps.peekFirst() > 3000) {
            requestTimestamps.pollFirst();
        }
        double currentTps = requestTimestamps.size() / 3.0; // requests per sec over last 3s window

        long elapsedSec = startTime == 0 ? 0 : Math.max(1, ((endTime == 0 ? now : endTime) - startTime) / 1000);
        double overallTps = (double) totalRequests / elapsedSec;

        return new LiveMetricsSnapshot(
                activeThreads,
                totalRequests,
                totalErrors,
                errorRate,
                avgLatency,
                currentTps,
                overallTps,
                totalBytes,
                totalRequests == 0 ? 0.0 : (double) totalBytes / totalRequests,
                elapsedSec
        );
    }

    public List<SampleResultRecord> getRecentRecords() {
        return recentRecords;
    }

    public long getTotalRequests() {
        return totalRequests;
    }

    public long getTotalErrors() {
        return totalErrors;
    }

    public Collection<StepSummaryStat> getStepSummaries() {
        return stepStats.values();
    }

    public Map<Long, SecondBucket> getSecondBuckets() {
        return secondBuckets;
    }

    public List<Long> getAllLatencies() {
        synchronized (this) { return new ArrayList<>(allLatencies); }
    }

    public synchronized void finish() {
        endTime = System.currentTimeMillis();
        activeThreads = 0;
        requestTimestamps.clear();
    }

    /** Call only after the final report has been copied and saved. Listeners survive for the next run. */
    public synchronized void releaseRunData() {
        reset();
        startTime = 0;
    }

    public void addSnapshotListener(Consumer<LiveMetricsSnapshot> listener) {
        snapshotListeners.add(listener);
    }

    public void addRecordListener(Consumer<SampleResultRecord> listener) {
        recordListeners.add(listener);
    }

    public static class SecondBucket {
        private final long secondEpoch;
        private long totalRequests = 0;
        private long successCount = 0;
        private long failCount = 0;
        private long totalLatency = 0;
        private int maxActiveThreads;
        private final Map<String, long[]> stepStats = new ConcurrentHashMap<>(); // step -> [totalLatency, count]

        public SecondBucket(long secondEpoch) {
            this.secondEpoch = secondEpoch;
        }

        public synchronized void addSample(SampleResultRecord record) {
            totalRequests++;
            if (record.isSuccess()) {
                successCount++;
            } else {
                failCount++;
            }
            long ms = record.getResponseTimeMs();
            totalLatency += ms;
            stepStats.computeIfAbsent(record.getSampleLabel(), k -> new long[2]);
            long[] arr = stepStats.get(record.getSampleLabel());
            arr[0] += ms;
            arr[1]++;
        }

        public long getSecondEpoch() { return secondEpoch; }
        public long getTotalRequests() { return totalRequests; }
        public int getMaxActiveThreads() { return maxActiveThreads; }
        public long getSuccessCount() { return successCount; }
        public long getFailCount() { return failCount; }
        public double getAvgLatency() { return totalRequests == 0 ? 0 : (double) totalLatency / totalRequests; }
        public Map<String, long[]> getStepStats() { return stepStats; }
    }

    public static class LiveMetricsSnapshot {
        public final int activeThreads;
        public final long totalRequests;
        public final long totalErrors;
        public final double errorRate;
        public final double avgLatency;
        public final double currentTps;
        public final double overallTps;
        public final long totalBytes;
        public final double averageBytes;
        public final long elapsedSeconds;

        public LiveMetricsSnapshot(int activeThreads, long totalRequests, long totalErrors,
                                   double errorRate, double avgLatency, double currentTps,
                                   double overallTps, long totalBytes,
                                   double averageBytes, long elapsedSeconds) {
            this.activeThreads = activeThreads;
            this.totalRequests = totalRequests;
            this.totalErrors = totalErrors;
            this.errorRate = errorRate;
            this.avgLatency = avgLatency;
            this.currentTps = currentTps;
            this.overallTps = overallTps;
            this.totalBytes = totalBytes;
            this.averageBytes = averageBytes;
            this.elapsedSeconds = elapsedSeconds;
        }
    }
}
