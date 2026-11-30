/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.JSON;
import static io.lettuce.scenario.sch.Support.out;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Writes every observed event as one JSON object per line, for the timeline viewer. The file is {@code -Dtrace=<file>}, default
 * {@code target/sch-trace/<time>-<scenario>-<run id>.jsonl}; {@code -Dtrace=none} disables it.
 */
final class Trace {

    private final Clock clock;

    private BufferedWriter writer;

    private Path file;

    // tells the files of one run apart from those of other runs of the same scenario
    final String runId = UUID.randomUUID().toString().substring(0, 6);

    Trace(Clock clock) {
        this.clock = clock;
    }

    /**
     * @return name of the scenario, from the system properties that select it
     */
    static String scenario() {

        return System.getProperty("effect") != null
                ? System.getProperty("effect") + "-" + System.getProperty("trigger", "migrate")
                : "none".equals(System.getProperty("trigger")) ? "no-migration" : "shard-migration";
    }

    void open() throws IOException {

        String target = System.getProperty("trace");

        if ("none".equals(target)) {
            return;
        }

        file = target != null ? Paths.get(target)
                : Paths.get("target", "sch-trace", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                        + "-" + scenario() + "-" + runId + ".jsonl");
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
        writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
    }

    synchronized boolean enabled() {
        return writer != null;
    }

    /**
     * @return a new event of the given type, stamped with the seconds since start
     */
    ObjectNode event(String type) {
        return JSON.createObjectNode().put("t", Math.round(clock.seconds() * 1000) / 1000.0).put("type", type);
    }

    synchronized void emit(ObjectNode event) {

        if (writer == null) {
            return;
        }

        try {
            writer.write(event.toString());
            writer.newLine();
        } catch (IOException e) {
            out.println("Cannot write trace: " + e);
        }
    }

    void close() {

        synchronized (this) {
            if (writer == null) {
                return;
            }
            try {
                writer.close();
            } catch (IOException e) {
                out.println("Cannot close trace: " + e);
            }
            writer = null;
        }

        out.println("Trace written to " + file.toAbsolutePath());
    }

}
