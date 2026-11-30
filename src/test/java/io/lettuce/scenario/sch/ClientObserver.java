/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.abbreviate;
import static io.lettuce.scenario.sch.Support.address;
import static io.lettuce.scenario.sch.Support.describe;
import static io.lettuce.scenario.sch.Support.masters;
import static io.lettuce.scenario.sch.Support.render;
import static io.lettuce.scenario.sch.Support.sleep;
import static io.lettuce.scenario.sch.Support.slotBounds;

import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.atomic.LongAdder;

import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.api.push.PushMessage;
import io.lettuce.core.cluster.RedisClusterClient;
import io.lettuce.core.cluster.event.AskRedirectionEvent;
import io.lettuce.core.cluster.event.ClusterTopologyChangedEvent;
import io.lettuce.core.cluster.event.MovedRedirectionEvent;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.event.Event;
import io.lettuce.core.event.cluster.AdaptiveRefreshTriggeredEvent;
import io.lettuce.core.event.connection.DisconnectedEvent;
import io.lettuce.core.event.connection.ReconnectFailedEvent;
import io.lettuce.core.metrics.CommandLatencyRecorder;
import io.lettuce.core.protocol.CommandArgs;
import io.lettuce.core.protocol.ProtocolKeyword;
import io.lettuce.core.protocol.RedisCommand;

/**
 * What is tracked for one client, and through which public API:
 * <ul>
 * <li>{@link #onPush}: {@code SMIGRATING} / {@code SMIGRATED} push notifications, from a {@code PushListener} on every cluster
 * connection. For {@code SCH-ON} they also drive the {@link Phase} of the run,</li>
 * <li>{@link #onEvent}: redirections, disconnects, failed reconnects, adaptive refresh triggers and topology changes, from the
 * client's {@code EventBus},</li>
 * <li>{@link #servedByRecorder}: the node that answered each command of the fixed-rate workload, from a
 * {@link CommandLatencyRecorder},</li>
 * <li>{@link #watchRouting}: when the first migrating slot is routed to another node, from the client's partitions.</li>
 * </ul>
 * The outcome of every command is recorded by the {@link Workload} from its future. Start and end of a topology refresh come
 * from {@link TracedClusterClient}.
 */
final class ClientObserver {

    private final RunContext run;

    private final String name;

    // drives the phases; the other clients are bucketed by them
    private final boolean phaseDriver;

    private final ClientResults results;

    ClientObserver(RunContext run, String name, boolean phaseDriver, ClientResults results) {
        this.run = run;
        this.name = name;
        this.phaseDriver = phaseDriver;
        this.results = results;
    }

    CommandLatencyRecorder servedByRecorder() {
        return new ServedByRecorder();
    }

    void onPush(String connection, RedisClusterNode node, PushMessage message) {

        String type = message.getType();

        if (!"SMIGRATING".equals(type) && !"SMIGRATED".equals(type)) {
            return;
        }

        List<Object> content = message.getContent();
        Object seqId = content.size() > 1 ? content.get(1) : null;
        String id = type + " seq=" + seqId;
        results.pushes.computeIfAbsent(id, k -> new LongAdder()).increment();
        run.trace.emit(run.trace.event("push").put("client", name).put("connection", connection).put("node", describe(node))
                .put("name", type).put("seq", String.valueOf(seqId)).put("us", (System.nanoTime() - run.clock.startedAt) / 1000)
                .put("message", render(content)));

        // copies of a notification arrive on every connection; only the first one of a sequence id moves the phase
        if (!phaseDriver || !(seqId instanceof Long)
                || (Long) seqId <= run.migration.lastSeqId.getAndAccumulate((Long) seqId, Math::max)) {
            return;
        }

        if ("SMIGRATING".equals(type)) {
            int[] bounds = content.size() > 2 && content.get(2) instanceof ByteBuffer
                    ? slotBounds(StringCodec.UTF8.decodeKey(((ByteBuffer) content.get(2)).duplicate()))
                    : new int[0];
            if (bounds.length > 0) {
                run.migration.watchedSlot = bounds[0];
            }
            if (run.migration.smigratingAt < 0) {
                run.migration.smigratingAt = run.clock.seconds();
            }
            run.migration.transition(Phase.MIGRATING, id, Phase.BEFORE, Phase.AFTER);
            run.environment.timeRefreshSteps("SMIGRATING");
        } else {
            if (run.migration.smigratedAt < 0) {
                run.migration.smigratedAt = run.clock.seconds();
            }
            run.migration.recordMigrations(content);
            run.migration.transition(Phase.REFRESHING, id, Phase.BEFORE, Phase.MIGRATING, Phase.AFTER);
            run.environment.timeRefreshSteps("SMIGRATED");
        }
    }

    void onEvent(Event event) {

        Phase current = run.migration.phase();

        if (event instanceof MovedRedirectionEvent) {
            results.events.get(current).get(EventKind.MOVED).increment();
            clientEvent("moved", ((MovedRedirectionEvent) event).getMessage());
        } else if (event instanceof AskRedirectionEvent) {
            results.events.get(current).get(EventKind.ASK).increment();
            clientEvent("ask", ((AskRedirectionEvent) event).getMessage());
        } else if (event instanceof DisconnectedEvent) {
            results.events.get(current).get(EventKind.DISCONNECTED).increment();
            clientEvent("disconnected", String.valueOf(((DisconnectedEvent) event).remoteAddress()));
        } else if (event instanceof ReconnectFailedEvent) {
            results.events.get(current).get(EventKind.RECONNECT_FAILED).increment();
            clientEvent("reconnect-failed", String.valueOf(((ReconnectFailedEvent) event).remoteAddress()));
        } else if (event instanceof AdaptiveRefreshTriggeredEvent) {
            clientEvent("adaptive-trigger", event.getClass().getSimpleName());
        } else if (event instanceof ClusterTopologyChangedEvent) {
            results.events.get(current).get(EventKind.TOPOLOGY_CHANGED).increment();
            topologyChanged((ClusterTopologyChangedEvent) event);
            if (results.topologyChangedAt < 0 && run.migration.smigratingAt >= 0) {
                results.topologyChangedAt = run.clock.seconds();
            }
            if (!phaseDriver || !run.migration.transition(Phase.AFTER, name + " topology changed", Phase.REFRESHING)) {
                run.timeline.add(name + " topology changed (phase " + current + ")");
            }
        }
    }

    private void clientEvent(String eventName, String detail) {
        run.trace.emit(
                run.trace.event("client").put("client", name).put("name", eventName).put("detail", abbreviate(detail, 160)));
    }

    private void topologyChanged(ClusterTopologyChangedEvent event) {

        ObjectNode node = run.trace.event("client").put("client", name).put("name", "topology-changed");
        node.set("before", masters(event.before()));
        node.set("after", masters(event.after()));
        run.trace.emit(node);
    }

    /**
     * Reports when this client starts routing the first migrating slot to another node.
     */
    void watchRouting(RedisClusterClient client) {

        String owner = null;

        while (run.running.get()) {

            int slot = run.migration.watchedSlot;
            RedisClusterNode master = slot < 0 ? null : client.getPartitions().getMasterBySlot(slot);
            String current = master == null ? null : describe(master);

            if (owner != null && current != null && !owner.equals(current)) {
                run.trace.emit(run.trace.event("client").put("client", name).put("name", "routing-switched").put("detail",
                        "slot " + slot + ": " + owner + " -> " + current));
                if (results.routingSwitchedAt < 0) {
                    results.routingSwitchedAt = run.clock.seconds();
                }
            }
            if (current != null) {
                owner = current;
            }

            // the switch can be seen before this client's SMIGRATED handler has moved the phase
            if (phaseDriver && results.routingSwitchedAt >= 0) {
                run.migration.transition(Phase.AFTER, name + " routing switched", Phase.REFRESHING);
            }

            sleep(5);
        }
    }

    /**
     * Notes for every completed command of the fixed-rate workload which node served it and when it was sent.
     */
    private class ServedByRecorder implements CommandLatencyRecorder {

        @Override
        public void recordCommandLatency(SocketAddress local, SocketAddress remote, RedisCommand<?, ?, ?> command,
                long firstResponseLatency, long completionLatency) {

            CommandArgs<?, ?> args = command.getArgs();
            ByteBuffer encodedKey = args != null ? args.getFirstEncodedKey() : null;

            if (encodedKey == null) {
                return;
            }

            Shard shard = run.fixture.shardByKey.get(StringCodec.UTF8.decodeKey(encodedKey.duplicate()));
            ShardStats[] stats = results.shardStats;

            if (shard == null || shard.index >= stats.length) {
                return;
            }

            String node = address(remote);
            double sentAt = run.clock.seconds() - completionLatency / 1_000_000_000.0;
            boolean[] first = new boolean[1];
            Served served = stats[shard.index].servedBy.computeIfAbsent(node, n -> {
                first[0] = true;
                return new Served();
            });

            served.commands.increment();
            served.sent(sentAt);
            if (run.migration.smigratedAt >= 0 && sentAt >= run.migration.smigratedAt) {
                served.afterSmigrated.increment();
            }

            if (first[0]) {
                run.trace.emit(run.trace.event("client").put("client", name).put("name", "served-by").put("shard", shard.index)
                        .put("node", node).put("sentAt", Math.round(sentAt * 1000) / 1000.0)
                        .put("detail", "shard " + shard.index + " (" + shard.slots() + "): " + node));
            }
        }

        @Override
        public void recordCommandLatency(SocketAddress local, SocketAddress remote, ProtocolKeyword commandType,
                long firstResponseLatency, long completionLatency) {
            // commands are reported through the overload that carries the command
        }

    }

}
