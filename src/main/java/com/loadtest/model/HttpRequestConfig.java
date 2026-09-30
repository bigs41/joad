package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
    private List<KeyValuePair> pathVariables = new ArrayList<>();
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

    public List<KeyValuePair> getPathVariables() {
        if (pathVariables == null) pathVariables = new ArrayList<>();
        return pathVariables;
    }

    public void setPathVariables(List<KeyValuePair> pathVariables) {
        this.pathVariables = pathVariables;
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

    /**
     * Cleans double quotes and encoded quotes from the path portion of a URL.
     * Query parameters and hashes are preserved.
     */
    public static String cleanQuotesFromPath(String url) {
        if (url == null || url.isEmpty()) return url;
        int queryIdx = url.indexOf('?');
        int hashIdx = url.indexOf('#');
        int splitIdx = -1;
        if (queryIdx != -1 && hashIdx != -1) {
            splitIdx = Math.min(queryIdx, hashIdx);
        } else if (queryIdx != -1) {
            splitIdx = queryIdx;
        } else if (hashIdx != -1) {
            splitIdx = hashIdx;
        }

        if (splitIdx != -1) {
            String pathPart = url.substring(0, splitIdx);
            String suffix = url.substring(splitIdx);
            return pathPart.replace("\"", "").replace("%22", "") + suffix;
        } else {
            return url.replace("\"", "").replace("%22", "");
        }
    }

    /**
     * Extracts path variable keys from URL, matching both ':var' and '{var}'
     * (e.g. '/api/chat/chats/:employee_id/unread-count' -> ['employee_id'])
     * (e.g. '/api/chat/chats/{userId}/unread-count' -> ['userId'])
     */
    public static List<String> extractPathVariables(String url) {
        if (url == null || url.isBlank()) return Collections.emptyList();
        List<String> keys = new ArrayList<>();

        // 1. :param (starts with letter or underscore, preceded by / or start or quote)
        Pattern colonPattern = Pattern.compile("(?:^|/|\"):([a-zA-Z_][a-zA-Z0-9_-]*)(?=\"|/|\\?|#|$)");
        Matcher colonMatcher = colonPattern.matcher(url);
        while (colonMatcher.find()) {
            String key = colonMatcher.group(1);
            if (!keys.contains(key)) keys.add(key);
        }

        // 2. {param} (not preceded by $, not double braces {{)
        Pattern bracePattern = Pattern.compile("(?<![\\$\\{])\\{([a-zA-Z_][a-zA-Z0-9_-]*)\\}(?!\\})");
        Matcher braceMatcher = bracePattern.matcher(url);
        while (braceMatcher.find()) {
            String key = braceMatcher.group(1);
            if (!keys.contains(key)) keys.add(key);
        }

        return keys;
    }

    /**
     * Resolves path variables by replacing ':key' and '{key}' with values from pathVars.
     * Also converts Postman '{{var}}' to JMeter '${var}'.
     * Any unmapped :var or {var} in URL is automatically resolved to JMeter variable syntax '${var}'.
     * Any quotes surrounding path variables or values are completely stripped so no '"' appears in path.
     * Disabled variables are preserved as-is.
     */
    public static String resolvePathVariables(String rawUrl, List<KeyValuePair> pathVars) {
        if (rawUrl == null || rawUrl.isBlank()) return rawUrl;
        String result = rawUrl;

        Set<String> disabledKeys = new HashSet<>();

        // 1. Replace explicitly configured path variables
        if (pathVars != null) {
            for (KeyValuePair kv : pathVars) {
                if (kv.getKey() == null || kv.getKey().isBlank()) continue;
                String k = kv.getKey().trim();
                if (!kv.isEnabled()) {
                    disabledKeys.add(k);
                    continue;
                }

                String val = kv.getValue() != null ? kv.getValue().trim() : "";
                if (val.isEmpty()) {
                    disabledKeys.add(k); // Keep placeholder if user hasn't typed a value yet
                    continue;
                }

                // Strip leading/trailing quotes from path variable values (e.g. "86427462" -> 86427462)
                while ((val.startsWith("\"") && val.endsWith("\"") && val.length() >= 2) ||
                       (val.startsWith("'") && val.endsWith("'") && val.length() >= 2)) {
                    val = val.substring(1, val.length() - 1).trim();
                }

                // Convert Postman {{var}} to JMeter ${var}
                if (val.startsWith("{{") && val.endsWith("}}")) {
                    val = "${" + val.substring(2, val.length() - 2).trim() + "}";
                }

                // Replace :key
                Pattern pColon = Pattern.compile("(^|/|\"):?" + Pattern.quote(k) + "(?=\"|/|\\?|#|$)");
                Matcher mColon = pColon.matcher(result);
                StringBuffer sbColon = new StringBuffer();
                while (mColon.find()) {
                    String prefix = mColon.group(1);
                    if (prefix.equals("\"")) prefix = "";
                    mColon.appendReplacement(sbColon, Matcher.quoteReplacement(prefix + val));
                }
                mColon.appendTail(sbColon);
                result = sbColon.toString();

                // Replace {key} (excluding ${...} and {{...}})
                result = result.replaceAll("(?<![\\$\\{])\\{" + Pattern.quote(k) + "\\}(?!\\})", Matcher.quoteReplacement(val));
            }
        }

        // 2. Fallback for any unmapped remaining :var -> ${var}
        Pattern remainingColon = Pattern.compile("(^|/|\"):([a-zA-Z_][a-zA-Z0-9_-]*)(?=\"|/|\\?|#|$)");
        Matcher mRemColon = remainingColon.matcher(result);
        StringBuffer sbRem = new StringBuffer();
        while (mRemColon.find()) {
            String prefix = mRemColon.group(1);
            if (prefix.equals("\"")) prefix = "";
            String varName = mRemColon.group(2);
            if (disabledKeys.contains(varName)) {
                mRemColon.appendReplacement(sbRem, Matcher.quoteReplacement(prefix + ":" + varName));
            } else {
                mRemColon.appendReplacement(sbRem, Matcher.quoteReplacement(prefix + "${" + varName + "}"));
            }
        }
        mRemColon.appendTail(sbRem);
        result = sbRem.toString();

        // 3. Fallback for any unmapped remaining {var} -> ${var} (excluding ${...} and {{...}})
        Pattern remainingBrace = Pattern.compile("(?<![\\$\\{])\\{([a-zA-Z_][a-zA-Z0-9_-]*)\\}(?!\\})");
        Matcher mRemBrace = remainingBrace.matcher(result);
        StringBuffer sbBrace = new StringBuffer();
        while (mRemBrace.find()) {
            String varName = mRemBrace.group(1);
            if (disabledKeys.contains(varName)) {
                mRemBrace.appendReplacement(sbBrace, Matcher.quoteReplacement("{" + varName + "}"));
            } else {
                mRemBrace.appendReplacement(sbBrace, Matcher.quoteReplacement("${" + varName + "}"));
            }
        }
        mRemBrace.appendTail(sbBrace);
        result = sbRem.toString();

        // 4. Ensure no quotes in path
        result = cleanQuotesFromPath(result);

        return result;
    }

    /**
     * Returns the URL with all path variables resolved and quotes stripped.
     */
    public String getResolvedUrl() {
        return resolvePathVariables(this.url, this.pathVariables);
    }
}
