package com.loadtest.util;

import com.loadtest.model.HttpMethod;
import com.loadtest.model.HttpRequestConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CurlImporterTest {
    @Test
    void importsPostJsonCommand() {
        HttpRequestConfig request = CurlImporter.parse(
                "curl --request POST 'https://api.example.com/users' "
                        + "-H 'Content-Type: application/json' -H 'Authorization: Bearer ${token}' "
                        + "--data-raw '{\"name\":\"Ada Lovelace\"}'");

        assertEquals(HttpMethod.POST, request.getMethod());
        assertEquals("https://api.example.com/users", request.getUrl());
        assertEquals(2, request.getHeaders().size());
        assertEquals(HttpRequestConfig.BodyType.JSON, request.getBodyType());
        assertEquals("{\"name\":\"Ada Lovelace\"}", request.getBody());
    }

    @Test
    void infersPostForDataAndSupportsMultilineShellCommand() {
        String command = "curl 'https://api.example.com/login' \\\n+"
                + "  -H 'Accept: application/json' \\\n+"
                + "  -d 'username=demo&password=secret'";
        HttpRequestConfig request = CurlImporter.parse(command);

        assertEquals(HttpMethod.POST, request.getMethod());
        assertEquals(HttpRequestConfig.BodyType.RAW, request.getBodyType());
        assertEquals("username=demo&password=secret", request.getBody());
    }
}
