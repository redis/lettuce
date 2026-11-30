/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.JSON;
import static io.lettuce.scenario.sch.Support.abbreviate;
import static io.lettuce.scenario.sch.Support.out;
import static io.lettuce.scenario.sch.Support.sleep;
import static io.lettuce.scenario.sch.Support.startThread;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisException;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.cluster.SlotHash;
import io.lettuce.core.protocol.ProtocolVersion;

/**
 * Asks the database endpoint for {@code CLUSTER SLOTS} every 200 ms on a plain connection and reports every change of the reply
 * as one event: slot ranges that changed owner, masters that appeared, masters that disappeared. It shows when the server
 * changes the topology, independent of when a client learns about it.
 */
final class ControlProbe {

    private final RunContext run;

    private final RedisClient client;

    private final Thread thread;

    private StatefulRedisConnection<String, String> connection;

    // owner of every slot in the last reply, or null before the first one
    private String[] owners;

    private boolean reachable = true;

    ControlProbe(RunContext run, RedisURI uri) {

        this.run = run;
        this.client = RedisClient.create(uri);
        this.client.setOptions(ClientOptions.builder().protocolVersion(ProtocolVersion.RESP3)
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS).build());
        this.thread = startThread("control-probe", this::probe);
    }

    private void probe() {

        while (run.running.get()) {

            try {
                if (connection == null) {
                    connection = client.connect();
                }
                report(connection.async().clusterSlots().get(1, TimeUnit.SECONDS));
                reachable(true, "");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (TimeoutException | ExecutionException | RedisException e) {
                reachable(false, String.valueOf(e.getCause() != null ? e.getCause() : e));
            } catch (RuntimeException e) {
                // a defect in this probe, not an unreachable endpoint
                run.trace.emit(run.trace.event("cluster").put("name", "probe-error").put("detail",
                        abbreviate(String.valueOf(e), 160)));
                e.printStackTrace(out);
                return;
            }

            sleep(200);
        }
    }

    private void reachable(boolean now, String detail) {

        if (now != reachable) {
            reachable = now;
            run.trace.emit(run.trace.event("cluster").put("name", now ? "control-restored" : "control-lost").put("detail",
                    abbreviate(detail, 160)));
        }
    }

    private void report(List<Object> clusterSlots) {

        String[] current = new String[SlotHash.SLOT_COUNT];
        Map<String, ObjectNode> masters = new TreeMap<>();

        for (Object entry : clusterSlots) {
            List<?> range = (List<?>) entry;
            String master = hostAndPort(range.get(2));
            int from = ((Long) range.get(0)).intValue();
            int to = ((Long) range.get(1)).intValue();
            Arrays.fill(current, from, to + 1, master);

            ObjectNode node = masters.computeIfAbsent(master, m -> JSON.createObjectNode().put("node", m).put("slots", 0));
            node.put("slots", node.get("slots").asInt() + to - from + 1);
            node.put("ranges", (node.has("ranges") ? node.get("ranges").asText() + "," : "") + from + "-" + to);
            if (!node.has("replicas")) {
                ArrayNode replicas = node.putArray("replicas");
                for (int i = 3; i < range.size(); i++) {
                    replicas.add(hostAndPort(range.get(i)));
                }
            }
        }

        if (owners == null) {
            ObjectNode topology = run.trace.event("cluster").put("name", "topology");
            topology.putArray("masters").addAll(masters.values());
            run.trace.emit(topology);
        } else if (!Arrays.equals(owners, current)) {
            run.trace.emit(change(owners, current));
        }

        owners = current;
    }

    /**
     * One event per changed reply: the slot ranges that changed owner, and the masters that appeared in or disappeared from the
     * reply.
     */
    private ObjectNode change(String[] before, String[] after) {

        // "from -> to" in order of first slot -> { from, to, ranges, count }
        Map<String, ObjectNode> moves = new LinkedHashMap<>();
        int start = -1;

        for (int slot = 0; slot <= SlotHash.SLOT_COUNT; slot++) {

            boolean last = slot == SlotHash.SLOT_COUNT;
            boolean moved = !last && !Objects.equals(before[slot], after[slot]);
            boolean sameMove = moved && start >= 0 && Objects.equals(before[slot], before[start])
                    && Objects.equals(after[slot], after[start]);

            if (start >= 0 && !sameMove) {
                ObjectNode move = moves.computeIfAbsent(before[start] + " -> " + after[start], k -> JSON.createObjectNode());
                move.put("from", before[start]).put("to", after[start]);
                move.put("slots", (move.has("slots") ? move.get("slots").asText() + "," : "") + start + "-" + (slot - 1));
                move.put("count", move.path("count").asInt() + slot - start);
                start = -1;
            }
            if (moved && start < 0) {
                start = slot;
            }
        }

        Set<String> previous = new TreeSet<>();
        Set<String> current = new TreeSet<>();
        for (int slot = 0; slot < SlotHash.SLOT_COUNT; slot++) {
            if (before[slot] != null) {
                previous.add(before[slot]);
            }
            if (after[slot] != null) {
                current.add(after[slot]);
            }
        }

        ObjectNode event = run.trace.event("cluster").put("name", "topology-changed");
        event.putArray("moved").addAll(moves.values());
        ArrayNode added = event.putArray("added");
        ArrayNode dropped = event.putArray("dropped");
        current.stream().filter(node -> !previous.contains(node)).forEach(added::add);
        previous.stream().filter(node -> !current.contains(node)).forEach(dropped::add);
        return event;
    }

    private String hostAndPort(Object node) {
        return ((List<?>) node).get(0) + ":" + ((List<?>) node).get(1);
    }

    void close() throws Exception {

        thread.join(3000);
        client.shutdownAsync(0, 2, TimeUnit.SECONDS).get(10, TimeUnit.SECONDS);
    }

}
