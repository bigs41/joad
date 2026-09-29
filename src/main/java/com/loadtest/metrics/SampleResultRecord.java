package com.loadtest.metrics;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class SampleResultRecord {
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
            .withZone(ZoneId.systemDefault());

    private final long timestamp;
    private final String sampleLabel;
    private final String method;
    private final String url;
    private final String responseCode;
    private final boolean success;
    private final long responseTimeMs;
    private final long bytes;
    private final String message;
    private final String threadName;
    private final String requestHeaders;
    private final String requestBody;
    private final String responseHeaders;
    private final String responseBody;

    public SampleResultRecord(long timestamp, String sampleLabel, String method, String url,
                              String responseCode, boolean success, long responseTimeMs,
                              long bytes, String message, String threadName) {
        this(timestamp, sampleLabel, method, url, responseCode, success, responseTimeMs,
                bytes, message, threadName, "", "", "", "");
    }

    public SampleResultRecord(long timestamp, String sampleLabel, String method, String url,
                              String responseCode, boolean success, long responseTimeMs,
                              long bytes, String message, String threadName,
                              String requestHeaders, String requestBody,
                              String responseHeaders, String responseBody) {
        this.timestamp = timestamp;
        this.sampleLabel = sampleLabel;
        this.method = method;
        this.url = url;
        this.responseCode = responseCode;
        this.success = success;
        this.responseTimeMs = responseTimeMs;
        this.bytes = bytes;
        this.message = message;
        this.threadName = threadName;
        this.requestHeaders = requestHeaders != null ? requestHeaders : "";
        this.requestBody = requestBody != null ? requestBody : "";
        this.responseHeaders = responseHeaders != null ? responseHeaders : "";
        this.responseBody = responseBody != null ? responseBody : "";
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getFormattedTime() {
        return TIME_FORMATTER.format(Instant.ofEpochMilli(timestamp));
    }

    public String getSampleLabel() {
        return sampleLabel;
    }

    public String getMethod() {
        return method;
    }

    public String getUrl() {
        return url;
    }

    public String getResponseCode() {
        return responseCode;
    }

    public boolean isSuccess() {
        return success;
    }

    public long getResponseTimeMs() {
        return responseTimeMs;
    }

    public long getBytes() {
        return bytes;
    }

    public String getMessage() {
        return message;
    }

    public String getThreadName() {
        return threadName;
    }

    public String getRequestHeaders() { return requestHeaders; }
    public String getRequestBody() { return requestBody; }
    public String getResponseHeaders() { return responseHeaders; }
    public String getResponseBody() { return responseBody; }
}
