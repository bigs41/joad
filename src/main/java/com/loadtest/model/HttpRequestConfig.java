package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class HttpRequestConfig {
    public enum BodyType {
        NONE,
        JSON,
        RAW,
        FORM_DATA
    }

    private HttpMethod method = HttpMethod.GET;
    private String url = "https://httpbin.org/get";
    private List<KeyValuePair> queryParams = new ArrayList<>();
    private List<KeyValuePair> headers = new ArrayList<>();
    private BodyType bodyType = BodyType.NONE;
    private String body = "";
    private int timeoutMs = 10000;

    public HttpRequestConfig() {
    }

    public HttpRequestConfig(HttpMethod method, String url) {
        this.method = method;
        this.url = url;
    }

    public HttpMethod getMethod() {
        return method;
    }

    public void setMethod(HttpMethod method) {
        this.method = method;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public List<KeyValuePair> getQueryParams() {
        return queryParams;
    }

    public void setQueryParams(List<KeyValuePair> queryParams) {
        this.queryParams = queryParams;
    }

    public List<KeyValuePair> getHeaders() {
        return headers;
    }

    public void setHeaders(List<KeyValuePair> headers) {
        this.headers = headers;
    }

    public BodyType getBodyType() {
        return bodyType;
    }

    public void setBodyType(BodyType bodyType) {
        this.bodyType = bodyType;
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public int getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(int timeoutMs) {
        this.timeoutMs = timeoutMs;
    }
}
