/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.JSON;
import static io.lettuce.scenario.sch.Support.abbreviate;
import static io.lettuce.scenario.sch.Support.counters;
import static io.lettuce.scenario.sch.Support.describe;
import static io.lettuce.scenario.sch.Support.probeKeyForSlot;
import static io.lettuce.scenario.sch.Support.sleep;
import static io.lettuce.scenario.sch.Support.startThread;

import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.LongAdder;

import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.MaintNotificationsConfig;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;
import io.lettuce.core.protocol.ProtocolVersion;

/**
 * Talks to one master endpoint without cluster routing, so the reply is what that endpoint itself answers.
 */
final class DirectProbe {

    private final RunContext run;

    final String node;

    final String key;

    final RedisClient client;

    final RedisURI uri;

    final Map<Phase, Map<EndpointReply, LongAdder>> results = counters(EndpointReply.class);

    final Thread thread;

    StatefulRedisConnection<String, String> connection;

    EndpointReply last;

    int changes;

    DirectProbe(RunContext run, RedisURI base, RedisClusterNode node) {

        this.run = run;
        this.node = describe(node);
        this.key = probeKeyForSlot(node.getSlots().get(0));

        this.uri = RedisURI.builder(base).withHost(node.getUri().getHost()).withPort(node.getUri().getPort()).build();
        this.client = RedisClient.create(uri);
        this.client.setOptions(ClientOptions.builder().protocolVersion(ProtocolVersion.RESP3)
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS).build());
        this.thread = startThread("direct-" + this.node, this::probe);
    }

    private void probe() {

        while (run.running.get()) {

            Phase current = run.migration.phase();
            String detail = "";
            EndpointReply result;

            try {
                if (connection == null) {
                    connection = client.connect();
                }
                // once slots have moved, ask every endpoint for a key in a moved slot
                connection.async().get(run.migration.migratedKey != null && involved() ? run.migration.migratedKey : key).get(1,
                        TimeUnit.SECONDS);
                result = EndpointReply.OK;
            } catch (ExecutionException e) {
                detail = String.valueOf(e.getCause().getMessage());
                if (e.getCause() instanceof RedisCommandExecutionException) {
                    result = detail.startsWith("MOVED") ? EndpointReply.MOVED : EndpointReply.OTHER_ERROR;
                } else {
                    result = EndpointReply.NOT_CONNECTED;
                }
            } catch (TimeoutException e) {
                result = EndpointReply.TIMEOUT;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                detail = String.valueOf(e.getMessage());
                result = EndpointReply.NOT_CONNECTED;
            }

            results.get(current).get(result).increment();

            if (result != last) {
                run.trace.emit(run.trace.event("endpoint").put("node", node).put("state", result.name()).put("detail",
                        abbreviate(detail, 160)));
            }

            if (result != last && changes++ < 20) {
                run.timeline.add("direct " + node + ": " + (last == null ? "start" : last) + " -> " + result
                        + (detail.isEmpty() ? "" : "  (" + (detail.length() > 70 ? detail.substring(0, 70) : detail) + ")"));
            }
            last = result;

            sleep(100);
        }
    }

    /**
     * Times the steps a topology refresh takes against this endpoint on a new connection: connect and handshake,
     * {@code CLUSTER NODES}, {@code INFO}; once without and once with maintenance notifications.
     */
    void timeRefreshSteps(String moment) {

        for (boolean maintenance : new boolean[] { false, true }) {
            startThread("refresh-steps-" + node, () -> {

                RedisClient stepClient = RedisClient.create(uri);
                stepClient.setOptions(ClientOptions.builder().protocolVersion(ProtocolVersion.RESP3)
                        .maintNotificationsConfig(
                                maintenance ? MaintNotificationsConfig.enabled() : MaintNotificationsConfig.disabled())
                        .build());
                ObjectNode steps = JSON.createObjectNode().put("type", "refresh-steps").put("node", node).put("moment", moment)
                        .put("maintenance", maintenance);
                long started = System.nanoTime();

                try {
                    StatefulRedisConnection<String, String> fresh = stepClient.connect();
                    steps.put("connectMs", (System.nanoTime() - started) / 1_000_000);
                    long sent = System.nanoTime();
                    String nodes = fresh.async().clusterNodes().get(20, TimeUnit.SECONDS);
                    steps.put("clusterNodesMs", (System.nanoTime() - sent) / 1_000_000);
                    steps.put("clusterNodes", nodes);
                    sent = System.nanoTime();
                    fresh.async().info().get(20, TimeUnit.SECONDS);
                    steps.put("infoMs", (System.nanoTime() - sent) / 1_000_000);
                } catch (Exception e) {
                    steps.put("error", abbreviate(String.valueOf(e.getCause() != null ? e.getCause() : e), 160));
                }

                steps.put("totalMs", (System.nanoTime() - started) / 1_000_000);
                steps.put("t", Math.round(run.clock.seconds() * 1000) / 1000.0);
                run.trace.emit(steps);
                stepClient.shutdownAsync(0, 1, TimeUnit.SECONDS);
            });
        }
    }

    /**
     * @return whether this endpoint is the source or the destination of a migration seen so far
     */
    private boolean involved() {

        for (String[] migration : run.migration.migrations) {
            if (node.equals(migration[0]) || node.equals(migration[1])) {
                return true;
            }
        }
        return false;
    }

    void close() throws Exception {

        thread.join(3000);
        client.shutdownAsync(0, 2, TimeUnit.SECONDS).get(10, TimeUnit.SECONDS);
    }

}
