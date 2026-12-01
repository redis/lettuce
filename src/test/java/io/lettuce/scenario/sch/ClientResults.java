/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.counters;
import static io.lettuce.scenario.sch.Support.millis;
import static io.lettuce.scenario.sch.Support.sum;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Everything recorded for one client, and the totals the report is built from.
 */
final class ClientResults {

    private final RunContext run;

    final String name;

    final SlotStats async;

    // seconds since start of the first topology change after SMIGRATING, or -1
    volatile double topologyChangedAt = -1;

    // seconds since start when the topology with the migrated slots on their destination was applied, or -1
    volatile double routingSwitchedAt = -1;

    // seconds since start when this client received its first SMIGRATED, or -1
    volatile double smigratedReceivedAt = -1;

    // topology refreshes started after SMIGRATED
    final LongAdder refreshes = new LongAdder();

    // of those, the full refreshes
    final LongAdder fullRefreshes = new LongAdder();

    // refreshes from the migration destinations that completed
    final LongAdder seededRefreshes = new LongAdder();

    // seconds since start when the first refresh from the migration destinations started, or -1
    volatile double seededRefreshStartedAt = -1;

    // SMIGRATED notifications whose destinations were all masters of the topology when received: updated in place
    final LongAdder knownDestinations = new LongAdder();

    // SMIGRATED notifications with a destination that was not: the topology is loaded from the destinations
    final LongAdder unknownDestinations = new LongAdder();

    final Map<Phase, Map<EventKind, LongAdder>> events = counters(EventKind.class);

    // node -> phase -> probe result
    final Map<String, Map<Phase, Map<ProbeResult, LongAdder>>> probes = new ConcurrentHashMap<>();

    // "TYPE seq=N" -> copies received
    final Map<String, LongAdder> pushes = new ConcurrentHashMap<>();

    final Map<String, LongAdder> errorSamples = new ConcurrentHashMap<>();

    // sample -> { first, last } seconds since start
    final Map<String, double[]> errorTimes = new ConcurrentHashMap<>();

    // fixed-rate workload per shard, in the order of the shards
    volatile ShardStats[] shardStats = new ShardStats[0];

    // fixed-rate commands without a result when the load ended
    volatile long unanswered;

    // commands per second the fixed-rate workload sent to each shard, or -1 while it runs
    volatile double achievedRate = -1;

    ClientResults(RunContext run, String name) {
        this.run = run;
        this.name = name;
        this.async = new SlotStats(run.clock);
    }

    /**
     * Creates the statistics of every shard of the fixture.
     */
    void initShards() {

        ShardStats[] stats = new ShardStats[run.fixture.shards.size()];
        for (int i = 0; i < stats.length; i++) {
            stats[i] = new ShardStats(run);
        }
        shardStats = stats;
    }

    /**
     * @param node address as in the topology and in SMIGRATED
     * @return what that node served for the shard, or {@code null}
     */
    Served served(Shard shard, String node) {

        ShardStats[] stats = shardStats;
        return node != null && shard.index < stats.length ? stats[shard.index].servedBy.get(node) : null;
    }

    long event(EventKind counter, Phase... phases) {
        return sum(events, counter, phases);
    }

    long probe(ProbeResult result, Phase... phases) {

        long total = 0;
        for (Map<Phase, Map<ProbeResult, LongAdder>> node : probes.values()) {
            total += sum(node, result, phases);
        }
        return total;
    }

    long errors(Phase... phases) {
        return async.errors(null, false, phases);
    }

    long pushCopies(String type) {

        long total = 0;
        for (Map.Entry<String, LongAdder> entry : pushes.entrySet()) {
            if (entry.getKey().startsWith(type + " ")) {
                total += entry.getValue().sum();
            }
        }
        return total;
    }

    /**
     * Writes the figures of the per-shard table to the trace, one event per shard.
     */
    void traceShards(boolean[] moved) {

        Phase[] migration = { Phase.MIGRATING, Phase.REFRESHING, Phase.AFTER };
        ShardStats[] stats = shardStats;

        for (Shard shard : run.fixture.shards) {

            if (shard.index >= stats.length) {
                continue;
            }

            ShardStats s = stats[shard.index];
            ObjectNode node = run.trace.event("shard-stats").put("client", name).put("shard", shard.index)
                    .put("moved", shard.moved(moved)).put("ok", s.count(Outcome.OK, migration))
                    .put("timeouts", s.count(Outcome.TIMEOUT, migration))
                    .put("connectionErrors", s.count(Outcome.CONNECTION_ERROR, migration))
                    .put("otherErrors",
                            s.count(Outcome.REDIRECT_EXHAUSTED, migration) + s.count(Outcome.COMMAND_ERROR, migration))
                    .put("slow", s.slow(migration)).put("gap", millis(s.longestGap()))
                    .put("gapBefore", millis(s.longestGapBefore())).put("failedBefore", s.failed(Phase.BEFORE))
                    .put("p50", s.latency(0.5)).put("p99", s.latency(0.99)).put("max", s.latency(1));

            ArrayNode served = node.putArray("servedBy");
            new TreeMap<>(s.servedBy).forEach((address, by) -> served.addObject().put("node", address)
                    .put("commands", by.commands.sum()).put("afterSmigrated", by.afterSmigrated.sum())
                    .put("firstSentAt", millis(by.firstSentAt())).put("lastSentAt", millis(by.lastSentAt())));
            run.trace.emit(node);
            traceFailures(shard, s);
        }
    }

    /**
     * Writes the failed commands of one shard to the trace: per outcome the seconds since start with failures and their count.
     */
    private void traceFailures(Shard shard, ShardStats stats) {

        ObjectNode event = run.trace.event("failures").put("client", name).put("shard", shard.index).put("slot",
                shard.firstSlot);
        ObjectNode outcomes = event.putObject("outcomes");
        int seconds = (int) Math.min(ShardStats.SECONDS, run.clock.seconds() + 1);

        for (Outcome outcome : Outcome.values()) {

            ObjectNode entry = null;

            for (int second = 0; second < seconds; second++) {
                long count = stats.failedBySecond[outcome.ordinal()].get(second);
                if (count == 0) {
                    continue;
                }
                if (entry == null) {
                    entry = outcomes.putObject(outcome.name()).put("message", stats.messages.getOrDefault(outcome, ""));
                    entry.putArray("seconds");
                    entry.putArray("counts");
                }
                ((ArrayNode) entry.get("seconds")).add(second);
                ((ArrayNode) entry.get("counts")).add(count);
            }
        }

        if (outcomes.size() > 0) {
            run.trace.emit(event);
        }
    }

    /**
     * @param moved the slots that moved, or {@code null} for all shards
     * @param inMoved whether to count the moved shards or the others; ignored if {@code moved} is {@code null}
     */
    long failed(boolean[] moved, boolean inMoved, Phase... phases) {

        long total = 0;
        ShardStats[] stats = shardStats;
        for (Shard shard : run.fixture.shards) {
            if (shard.index < stats.length && (moved == null || shard.moved(moved) == inMoved)) {
                total += stats[shard.index].failed(phases);
            }
        }
        return total;
    }

    long count(boolean[] moved, boolean inMoved, Outcome outcome, Phase... phases) {

        long total = 0;
        ShardStats[] stats = shardStats;
        for (Shard shard : run.fixture.shards) {
            if (shard.index < stats.length && shard.moved(moved) == inMoved) {
                total += stats[shard.index].count(outcome, phases);
            }
        }
        return total;
    }

    long slow(boolean[] moved, boolean inMoved, Phase... phases) {

        long total = 0;
        ShardStats[] stats = shardStats;
        for (Shard shard : run.fixture.shards) {
            if (shard.index < stats.length && shard.moved(moved) == inMoved) {
                total += stats[shard.index].slow(phases);
            }
        }
        return total;
    }

    /**
     * @return longest time without a successful reply on any of the moved (or the other) shards, or -1
     */
    double longestGap(boolean[] moved, boolean inMoved) {

        double longest = -1;
        ShardStats[] stats = shardStats;
        for (Shard shard : run.fixture.shards) {
            if (shard.index < stats.length && shard.moved(moved) == inMoved) {
                longest = Math.max(longest, stats[shard.index].longestGap());
            }
        }
        return longest;
    }

    long latency(boolean[] moved, double percentile) {

        long worst = -1;
        ShardStats[] stats = shardStats;
        for (Shard shard : run.fixture.shards) {
            if (shard.index < stats.length && shard.moved(moved)) {
                worst = Math.max(worst, stats[shard.index].latency(percentile));
            }
        }
        return worst;
    }

}
