/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.JSON;
import static io.lettuce.scenario.sch.Support.sleep;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.RedisURI;
import io.lettuce.scenario.FaultInjectionClient;

/**
 * Calls to the fault injector ({@code FAULT_INJECTION_API_URL}, default {@code http://127.0.0.1:20324}): its HTTP API for
 * actions and slot migrations, and {@code rladmin} commands through {@link FaultInjectionClient}.
 */
final class FaultInjector {

    static final Duration MIGRATION_TIMEOUT = Duration.ofMinutes(5);

    private static final FaultInjectionClient CLIENT = new FaultInjectionClient();

    private static final Pattern SHARD = Pattern
            .compile("db:(\\d+)\\s+(\\S+)\\s+(redis:\\d+)\\s+(node:\\d+)\\s+(master|slave)\\s+(\\S+).*");

    private FaultInjector() {
    }

    static FaultInjectionClient client() {
        return CLIENT;
    }

    /**
     * Adds the name and the shards of the database to the event, as {@code rladmin status shards} reports them: id, node, role
     * and slots.
     */
    static void describeShards(String bdbId, ObjectNode database) {

        String status = CLIENT.executeRladminCommandAndCaptureOutput(bdbId, "status shards").block(MIGRATION_TIMEOUT);
        ArrayNode shards = database.putArray("shards");

        for (String line : String.valueOf(status).split("\\n")) {
            Matcher matcher = SHARD.matcher(line.trim());
            if (matcher.matches() && matcher.group(1).equals(bdbId)) {
                database.put("name", matcher.group(2));
                shards.addObject().put("shard", matcher.group(3)).put("node", matcher.group(4)).put("role", matcher.group(5))
                        .put("slots", matcher.group(6));
            }
        }
    }

    /**
     * @return the URI of a database created by the fault injector, from its first endpoint
     */
    static RedisURI databaseUri(JsonNode database) {

        String endpoint = database.path("endpoints").path(0).asText();
        RedisURI.Builder uri = RedisURI.builder(RedisURI.create(endpoint.contains("://") ? endpoint : "redis://" + endpoint));

        if (database.hasNonNull("password") && !database.path("password").asText().isEmpty()) {
            uri.withPassword(database.path("password").asText().toCharArray());
        }

        return uri.build();
    }

    /**
     * Runs a fault injector action to completion.
     *
     * @return the output of the action
     */
    static JsonNode action(String type, JsonNode parameters) throws Exception {

        ObjectNode request = JSON.createObjectNode();
        request.put("type", type);
        request.set("parameters", parameters);

        JsonNode result = awaitAction(http("POST", "/action", request.toString()).path("action_id").asText());

        if (!"success".equals(result.path("status").asText())) {
            throw new IllegalStateException(type + " " + result.path("status").asText() + ": " + result.path("error"));
        }

        JsonNode output = result.path("output");

        if (output.isTextual()) {
            try {
                return JSON.readTree(output.asText());
            } catch (IOException e) {
                // plain text output
            }
        }

        return output;
    }

    static JsonNode awaitAction(String actionId) throws Exception {

        long deadline = System.nanoTime() + MIGRATION_TIMEOUT.toNanos();
        JsonNode result;

        do {
            sleep(1000);
            result = http("GET", "/action/" + actionId);
            String status = result.path("status").asText();
            if ("success".equals(status) || "failed".equals(status)) {
                return result;
            }
        } while (System.nanoTime() < deadline);

        return result;
    }

    static JsonNode http(String method, String path) throws IOException {
        return http(method, path, null);
    }

    static JsonNode http(String method, String path, String body) throws IOException {

        String base = System.getenv().getOrDefault("FAULT_INJECTION_API_URL", "http://127.0.0.1:20324");
        HttpURLConnection connection = (HttpURLConnection) new URL(base + path).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout((int) MIGRATION_TIMEOUT.toMillis());

        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            try (OutputStream stream = connection.getOutputStream()) {
                stream.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }

        try (InputStream in = connection.getResponseCode() < 400 ? connection.getInputStream() : connection.getErrorStream()) {
            JsonNode response = JSON.readTree(in);
            if (connection.getResponseCode() >= 400) {
                throw new IOException(method + " " + path + " -> " + connection.getResponseCode() + " " + response);
            }
            return response;
        }
    }

    static void rladmin(String bdbId, String command) {
        CLIENT.executeRladminCommand(bdbId, command, Duration.ofSeconds(1), MIGRATION_TIMEOUT).block(MIGRATION_TIMEOUT);
    }

}
