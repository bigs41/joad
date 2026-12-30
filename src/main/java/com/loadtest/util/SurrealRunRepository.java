package com.loadtest.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/** HTTP RPC client: bounded writes and reads, with an optional local persistent sidecar. */
final class SurrealRunRepository {
    private final ObjectMapper mapper = new ObjectMapper();
    private final Properties config = new Properties();
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final Path home = Path.of(System.getProperty("user.home"), ".echoload");
    private final String endpoint;
    private volatile boolean ready;
    private Process ownedServer;

    SurrealRunRepository() throws IOException {
        Path file = home.resolve("surrealdb.properties");
        if (Files.exists(file)) {
            try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { config.load(reader); }
        }
        endpoint = option("endpoint", "http://127.0.0.1:18765").replaceAll("/+$", "");
        URI uri = URI.create(endpoint);
        if (!List.of("http", "https").contains(uri.getScheme()) || uri.getHost() == null) {
            throw new IOException("SurrealDB endpoint must be an HTTP(S) URL");
        }
    }

    private String option(String key, String fallback) {
        String value = System.getProperty("echoload.surreal." + key);
        if (value == null) value = System.getenv("ECHOLOAD_SURREAL_" + key.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase(java.util.Locale.ROOT));
        return value == null ? config.getProperty(key, fallback) : value;
    }

    private boolean healthy() {
        try {
            return client.send(HttpRequest.newBuilder(URI.create(endpoint + "/health"))
                    .timeout(Duration.ofSeconds(2)).GET().build(), HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (Exception e) { return false; }
    }

    private synchronized void connect() throws Exception {
        if (ready) return;
        if (!healthy()) {
            if (!Boolean.parseBoolean(option("autoStart", "true")) || !endpoint.equals("http://127.0.0.1:18765")) {
                throw new IOException("Cannot connect to SurrealDB at " + endpoint);
            }
            Path binary = Path.of(option("binary", home.resolve("tools").resolve("surreal.exe").toString()));
            if (!Files.isRegularFile(binary)) {
                throw new IOException("SurrealDB is not installed. Run install-surrealdb.ps1, or configure "
                        + home.resolve("surrealdb.properties"));
            }
            Files.createDirectories(home);
            Path data = Path.of(option("dataDir", home.resolve("surrealdb").toString())).toAbsolutePath();
            ProcessBuilder builder = new ProcessBuilder(binary.toString(), "start", "--bind", "127.0.0.1:18765",
                    "--unauthenticated", "--log", "error", "surrealkv://" + data.toString().replace('\\', '/'));
            builder.environment().put("SURREAL_HTTP_MAX_RPC_BODY_SIZE", "67108864");
            builder.redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(home.resolve("surrealdb.log").toFile()));
            ownedServer = builder.start();
            Process started = ownedServer;
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                if (started.isAlive()) started.destroy();
            }, "EchoLoad-SurrealDB-Shutdown"));
            long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            while (!healthy() && System.nanoTime() < deadline) Thread.sleep(100);
            if (!healthy()) throw new IOException("Could not start SurrealDB. See " + home.resolve("surrealdb.log"));
        }
        // Provision once, and leave existing tables/data intact.
        if (Boolean.parseBoolean(option("autoProvision", endpoint.equals("http://127.0.0.1:18765") ? "true" : "false"))) {
            String namespace = option("namespace", "echoload");
            String database = option("database", "history");
            if (!namespace.matches("[a-zA-Z_][a-zA-Z0-9_]*") || !database.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
                throw new IOException("Auto-provisioned namespace/database names must contain letters, digits and underscores");
            }
            execute("DEFINE NAMESPACE IF NOT EXISTS " + namespace + "; USE NS " + namespace
                    + "; DEFINE DATABASE IF NOT EXISTS " + database + "; USE DB " + database + "; RETURN true;", Map.of());
        }
        execute("DEFINE TABLE IF NOT EXISTS echoload_run SCHEMALESS; "
                + "DEFINE TABLE IF NOT EXISTS echoload_request SCHEMALESS; "
                + "DEFINE INDEX IF NOT EXISTS echoload_run_started ON TABLE echoload_run FIELDS startedAt; "
                + "DEFINE INDEX IF NOT EXISTS echoload_request_page ON TABLE echoload_request FIELDS runId, sequence UNIQUE;", Map.of());
        ready = true;
    }

    JsonNode query(String sql, Map<String, ?> variables) throws Exception {
        connect();
        return execute(sql, variables);
    }

    private JsonNode execute(String sql, Map<String, ?> variables) throws Exception {
        ObjectNode body = mapper.createObjectNode();
        body.put("id", UUID.randomUUID().toString());
        body.put("method", "query");
        ArrayNode params = body.putArray("params");
        params.add(sql);
        params.add(mapper.valueToTree(variables));
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(endpoint + "/rpc"))
                .timeout(Duration.ofSeconds(Long.parseLong(option("timeoutSeconds", "60"))))
                .header("Accept", "application/json").header("Content-Type", "application/json")
                .header("Surreal-NS", option("namespace", "echoload"))
                .header("Surreal-DB", option("database", "history"));
        String token = option("token", "");
        String user = option("user", "");
        if (!token.isEmpty()) request.header("Authorization", "Bearer " + token);
        else if (!user.isEmpty()) request.header("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                (user + ":" + option("password", "")).getBytes(StandardCharsets.UTF_8)));
        HttpResponse<String> response;
        try {
            response = client.send(request.POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body),
                    StandardCharsets.UTF_8)).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            ready = false;
            throw new IOException("SurrealDB connection failed at " + endpoint, e);
        }
        if (response.statusCode() != 200) throw new IOException("SurrealDB HTTP " + response.statusCode()
                + ": " + response.body().substring(0, Math.min(500, response.body().length())));
        JsonNode rpc = mapper.readTree(response.body());
        if (rpc.has("error")) throw new IOException("SurrealDB: " + rpc.get("error"));
        JsonNode statements = rpc.get("result");
        if (statements == null || !statements.isArray() || statements.isEmpty()) throw new IOException("Invalid SurrealDB RPC response");
        for (JsonNode statement : statements) {
            if (!"OK".equals(statement.path("status").asText())) {
                throw new IOException("SurrealDB query failed: " + statement.path("result").asText());
            }
        }
        return statements.get(statements.size() - 1).path("result");
    }
}
