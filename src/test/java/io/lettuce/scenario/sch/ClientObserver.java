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
import static io.lettuce.scenario.sch.Support.millis;
import static io.lettuce.scenario.sch.Support.masters;
import static io.lettuce.scenario.sch.Support.render;
import static io.lettuce.scenario.sch.Support.sleep;
import static io.lettuce.scenario.sch.Support.slotBounds;

import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.LongAdder;

import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.api.push.PushMessage;
import io.lettuce.core.cluster.RedisClusterClient;
import io.lettuce.core.cluster.event.AskRedirectionEvent;
import io.lettuce.core.cluster.event.ClusterTopologyChangedEvent;
import io.lettuce.core.cluster.event.MovedRedirectionEvent;
import io.lettuce.core.cluster.models.partitions.Partitions;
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
 * connection, and whether the destinations of a {@code SMIGRATED} are masters of the client's topology at that moment. For
 * {@code SCH-ON} the notifications also drive the {@link Phase} of the run,</li>
 * <li>{@link #onEvent}: redirections, disconnects, failed reconnects, adaptive refresh triggers and topology changes, from the
 * client's {@code EventBus},</li>
 * <li>{@link #servedByRecorder}: the node that answered each command of the fixed-rate workload, from a
 * {@link CommandLatencyRecorder},</li>
 * <li>{@link #resolveSwitch}: when the migrated slots are routed to their destination, from the
 * {@code ClusterTopologyChangedEvent}s of the client.</li>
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

    // SMIGRATED notifications whose destinations were looked up
    private final Set<String> lookedUp = ConcurrentHashMap.newKeySet();

    private volatile RedisClusterClient client;

    private final List<TopologyChange> topologyChanges = new CopyOnWriteArrayList<>();

    ClientObserver(RunContext run, String name, boolean phaseDriver, ClientResults results) {
        this.run = run;
        this.name = name;
        this.phaseDriver = phaseDriver;
        this.results = results;
    }

    void attach(RedisClusterClient client) {
        this.client = client;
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

        if ("SMIGRATED".equals(type) && lookedUp.add(id)) {
            if (results.smigratedReceivedAt < 0) {
                results.smigratedReceivedAt = run.clock.seconds();
            }
            lookUpDestinations(content);
            resolveSwitch();
        }

        // copies of a notification arrive on every connection; only the first one of a sequence id moves the phase
        if (!phaseDriver || !(seqId instanceof Long)
                || (Long) seqId <= run.migration.lastSeqId.getAndAccumulate((Long) seqId, Math::max)) {
            return;
        }

        if ("SMIGRATING".equals(type)) {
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
            resolveSwitch();
        }
    }

    /**
     * Records whether the client can update its topology in place for this notification: every destination is a master of its
     * topology. Otherwise the client has to load the topology from the destinations.
     */
    private void lookUpDestinations(List<Object> content) {

        RedisClusterClient current = client;
        List<String[]> entries = MigrationState.entries(content);

        if (current == null || entries.isEmpty()) {
            return;
        }

        Partitions partitions = current.getPartitions();
        StringBuilder unknown = new StringBuilder();

        for (String[] entry : entries) {
            int colon = entry[1].lastIndexOf(':');
            RedisClusterNode destination = colon < 0 ? null
                    : partitions.getPartition(entry[1].substring(0, colon), Integer.parseInt(entry[1].substring(colon + 1)));
            if (destination == null || !destination.is(RedisClusterNode.NodeFlag.UPSTREAM)) {
                unknown.append(unknown.length() == 0 ? "" : ", ").append(entry[1]);
            }
        }

        if (unknown.length() == 0) {
            results.knownDestinations.increment();
            clientEvent("destinations-known", "in-place update expected");
        } else {
            results.unknownDestinations.increment();
            clientEvent("destinations-unknown", "refresh from the destinations expected: " + unknown);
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
            topologyChanges.add(new TopologyChange(run.clock.seconds(), ((ClusterTopologyChangedEvent) event).after()));
            resolveSwitch();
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
     * Sets the time the routing switched: the first topology change in which the migrated slots belong to their destination.
     * The event is published after the client and all its connections use the new topology.
     */
    synchronized void resolveSwitch() {

        List<String[]> migrations = run.migration.migrations;

        if (results.routingSwitchedAt >= 0 || migrations.isEmpty()) {
            return;
        }

        for (TopologyChange change : topologyChanges) {

            if (!routesToDestinations(change.after, migrations)) {
                continue;
            }

            results.routingSwitchedAt = change.at;
            ObjectNode event = run.trace.event("client").put("t", millis(change.at)).put("client", name)
                    .put("name", "routing-switched").put("detail", "migrated slots are routed to their destination");
            if (results.smigratedReceivedAt >= 0) {
                event.put("sinceReceivedMs", Math.round((change.at - results.smigratedReceivedAt) * 1000));
            }
            run.trace.emit(event);

            // the change can arrive before this client's SMIGRATED handler has moved the phase
            if (phaseDriver) {
                run.migration.transition(Phase.AFTER, name + " routing switched", Phase.REFRESHING);
            }
            return;
        }
    }

    private static boolean routesToDestinations(List<RedisClusterNode> topology, List<String[]> migrations) {

        for (String[] migration : migrations) {
            for (int slot : slotBounds(migration[2])) {
                if (!migration[1].equals(owner(topology, slot))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static String owner(List<RedisClusterNode> topology, int slot) {

        for (RedisClusterNode node : topology) {
            if (node.is(RedisClusterNode.NodeFlag.UPSTREAM) && node.hasSlot(slot)) {
                return describe(node);
            }
        }
        return null;
    }

    /**
     * The topology of the client after one {@code ClusterTopologyChangedEvent}.
     */
    private static class TopologyChange {

        final double at;

        final List<RedisClusterNode> after;

        TopologyChange(double at, List<RedisClusterNode> after) {
            this.at = at;
            this.after = after;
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
