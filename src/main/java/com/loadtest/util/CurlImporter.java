package com.loadtest.util;

import com.loadtest.model.HttpMethod;
import com.loadtest.model.HttpRequestConfig;
import com.loadtest.model.KeyValuePair;

import java.util.ArrayList;
import java.util.List;

/** Parses the request parts commonly copied from browser/devtools cURL commands. */
public final class CurlImporter {
    private CurlImporter() {
    }

    public static HttpRequestConfig parse(String command) {
        if (command == null || command.isBlank()) {
            throw new IllegalArgumentException("Paste a cURL command first.");
        }

        List<String> args = tokenize(command.replaceAll("\\\\\\r?\\n", " "));
        if (!args.isEmpty() && args.get(0).equalsIgnoreCase("curl")) {
            args.remove(0);
        }
        if (args.isEmpty()) {
            throw new IllegalArgumentException("The command does not contain cURL arguments.");
        }

        HttpRequestConfig request = new HttpRequestConfig();
        List<KeyValuePair> headers = new ArrayList<>();
        String body = null;
        HttpMethod explicitMethod = null;
        boolean hasForm = false;
        boolean getWithData = false;

        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.equals("-X") || arg.equals("--request")) {
                explicitMethod = parseMethod(next(args, ++i, arg));
            } else if (arg.startsWith("-X") && arg.length() > 2) {
                explicitMethod = parseMethod(arg.substring(2));
            } else if (arg.equals("-H") || arg.equals("--header")) {
                addHeader(headers, next(args, ++i, arg));
            } else if (arg.startsWith("--header=")) {
                addHeader(headers, arg.substring("--header=".length()));
            } else if (isBodyOption(arg)) {
                String value = next(args, ++i, arg);
                body = body == null ? value : body + "&" + value;
            } else if (arg.equals("-F") || arg.equals("--form")) {
                String value = next(args, ++i, arg);
                body = body == null ? value : body + "&" + value;
                hasForm = true;
            } else if (arg.equals("-G") || arg.equals("--get")) {
                getWithData = true;
            } else if (!arg.startsWith("-") || arg.startsWith("http://") || arg.startsWith("https://")) {
                if (request.getUrl().equals("https://httpbin.org/get")) {
                    request.setUrl(arg);
                }
            }
        }

        if (request.getUrl().equals("https://httpbin.org/get")) {
            throw new IllegalArgumentException("The cURL command does not contain a URL.");
        }

        request.setHeaders(headers);
        if (body != null && !body.isEmpty()) {
            request.setBody(body);
            request.setBodyType(hasForm ? HttpRequestConfig.BodyType.FORM_DATA : bodyType(headers));
        } else {
            request.setBody("");
            request.setBodyType(HttpRequestConfig.BodyType.NONE);
        }

        if (explicitMethod != null) {
            request.setMethod(explicitMethod);
        } else if (body != null) {
            request.setMethod(getWithData ? HttpMethod.GET : HttpMethod.POST);
        } else {
            request.setMethod(HttpMethod.GET);
        }
        return request;
    }

    private static boolean isBodyOption(String arg) {
        return arg.equals("-d") || arg.equals("--data") || arg.equals("--data-raw")
                || arg.equals("--data-binary") || arg.equals("--data-urlencode");
    }

    private static HttpRequestConfig.BodyType bodyType(List<KeyValuePair> headers) {
        for (KeyValuePair header : headers) {
            if (header.getKey().equalsIgnoreCase("content-type")
                    && header.getValue().toLowerCase().contains("json")) {
                return HttpRequestConfig.BodyType.JSON;
            }
        }
        return HttpRequestConfig.BodyType.RAW;
    }

    private static void addHeader(List<KeyValuePair> headers, String value) {
        int colon = value.indexOf(':');
        if (colon <= 0) {
            throw new IllegalArgumentException("Invalid header: " + value);
        }
        headers.add(new KeyValuePair(value.substring(0, colon).trim(), value.substring(colon + 1).trim()));
    }

    private static HttpMethod parseMethod(String value) {
        try {
            return HttpMethod.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported HTTP method: " + value);
        }
    }

    private static String next(List<String> args, int index, String option) {
        if (index >= args.size()) {
            throw new IllegalArgumentException("Missing value for " + option);
        }
        return args.get(index);
    }

    private static List<String> tokenize(String input) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (escaped) {
                current.append(c);
                escaped = false;
            } else if (c == '\\' && quote != '\'') {
                escaped = true;
            } else if (quote != 0) {
                if (c == quote) quote = 0;
                else current.append(c);
            } else if (c == '\'' || c == '"') {
                quote = c;
            } else if (Character.isWhitespace(c)) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (escaped) current.append('\\');
        if (quote != 0) throw new IllegalArgumentException("Unclosed quote in cURL command.");
        if (current.length() > 0) tokens.add(current.toString());
        return tokens;
    }
}
