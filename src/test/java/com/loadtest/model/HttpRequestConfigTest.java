package com.loadtest.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class HttpRequestConfigTest {

    @Test
    public void testExtractPathVariables() {
        // 1. Path with :colon
        List<String> keys1 = HttpRequestConfig.extractPathVariables("/api/chat/chats/:employee_id/unread-count/sp");
        assertEquals(List.of("employee_id"), keys1);

        // 2. Path with {brace}
        List<String> keys2 = HttpRequestConfig.extractPathVariables("/api/chat/chats/{userId}/unread-count");
        assertEquals(List.of("userId"), keys2);

        // 3. Path with both :colon and {brace}
        List<String> keys3 = HttpRequestConfig.extractPathVariables("http://localhost:3333/api/:org_id/users/{userId}");
        assertEquals(List.of("org_id", "userId"), keys3);

        // 4. Path with ${var} (standard JMeter variable - should NOT be extracted as path variable)
        List<String> keys4 = HttpRequestConfig.extractPathVariables("/api/users?token=${token}&app={{app}}");
        assertTrue(keys4.isEmpty());

        // 5. Empty or null path
        assertTrue(HttpRequestConfig.extractPathVariables("").isEmpty());
        assertTrue(HttpRequestConfig.extractPathVariables(null).isEmpty());
    }

    @Test
    public void testResolvePathVariables() {
        HttpRequestConfig req = new HttpRequestConfig(HttpMethod.GET, "/api/chat/chats/:employee_id/unread-count/{type}");
        req.getPathVariables().add(new KeyValuePair(true, "employee_id", "{{employee_token}}"));
        req.getPathVariables().add(new KeyValuePair(true, "type", "summary"));

        String resolved = req.getResolvedUrl();
        assertEquals("/api/chat/chats/${employee_token}/unread-count/summary", resolved);

        // Test with literal ID
        HttpRequestConfig req2 = new HttpRequestConfig(HttpMethod.GET, "/api/users/{userId}/profile");
        req2.getPathVariables().add(new KeyValuePair(true, "userId", "12345"));
        assertEquals("/api/users/12345/profile", req2.getResolvedUrl());

        // Test with disabled variable
        HttpRequestConfig req3 = new HttpRequestConfig(HttpMethod.GET, "/api/:module/:action");
        req3.getPathVariables().add(new KeyValuePair(false, "module", "orders"));
        req3.getPathVariables().add(new KeyValuePair(true, "action", "create"));
        assertEquals("/api/:module/create", req3.getResolvedUrl());

        // Test with empty value (should preserve placeholder)
        HttpRequestConfig req4 = new HttpRequestConfig(HttpMethod.GET, "/api/:module/list");
        req4.getPathVariables().add(new KeyValuePair(true, "module", ""));
        assertEquals("/api/:module/list", req4.getResolvedUrl());

        // Test with quoted value in path variable
        HttpRequestConfig req5 = new HttpRequestConfig(HttpMethod.GET, "/api/chat/chats/:employee_id/unread-count/sp");
        req5.getPathVariables().add(new KeyValuePair(true, "employee_id", "\"86427462\""));
        assertEquals("/api/chat/chats/86427462/unread-count/sp", req5.getResolvedUrl());

        // Test with quoted path in URL
        HttpRequestConfig req6 = new HttpRequestConfig(HttpMethod.GET, "http://localhost:3333/api/chat/chats/\"86427462\"/unread-count/sp");
        assertEquals("http://localhost:3333/api/chat/chats/86427462/unread-count/sp", req6.getResolvedUrl());

        // Test with quoted placeholder in URL
        HttpRequestConfig req7 = new HttpRequestConfig(HttpMethod.GET, "http://localhost:3333/api/chat/chats/\":employee_id\"/unread-count/sp");
        req7.getPathVariables().add(new KeyValuePair(true, "employee_id", "86427462"));
        assertEquals("http://localhost:3333/api/chat/chats/86427462/unread-count/sp", req7.getResolvedUrl());
    }
}
