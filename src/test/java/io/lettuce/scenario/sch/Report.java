/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.abbreviate;
import static io.lettuce.scenario.sch.Support.describe;
import static io.lettuce.scenario.sch.Support.out;
import static io.lettuce.scenario.sch.Support.slotBounds;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.ToDoubleFunction;
import java.util.function.ToLongFunction;

import io.lettuce.core.cluster.SlotHash;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;

/**
 * Prints the statistics of a run and evaluates the checks.
 */
final class Report {

    private final RunContext run;

    private int failedChecks;

    Report(RunContext run) {
        this.run = run;
    }

    int failedChecks() {
        return failedChecks;
    }

    void printStatistics(List<TestClient> clients) {

        out.println("Timeline (seconds since start):");
        for (String entry : run.timeline.entries()) {
            out.println("  " + entry);
        }

        for (TestClient client : clients) {
            printClient(client);
        }

        out.println();
        out.println("######## Direct probe of each master endpoint that existed at start (no cluster routing) ########");
        out.println("  key: own first slot; source and destination switch to a key in the first migrated slot after SMIGRATED"
                + (run.migration.migratedKey != null
                        ? " (" + run.migration.migratedKey + ", slot " + SlotHash.getSlot(run.migration.migratedKey) + ")"
                        : ""));
        for (DirectProbe probe : run.environment.directProbes) {
            out.println("  " + probe.node);
            printTable(EndpointReply.values(), probe.results);
        }

        Phase[] all = Phase.values();
        Phase[] migration = { Phase.MIGRATING, Phase.REFRESHING, Phase.AFTER };

        out.println();
        out.println("######## Comparison ########");
        StringBuilder header = new StringBuilder(String.format("  %-46s", ""));
        for (TestClient client : clients) {
            header.append(String.format(" %14s", client.name));
        }
        out.println(header);

        compare("MOVED redirections (all phases)", clients, c -> c.results.event(EventKind.MOVED, all));
        compare("MOVED redirections (AFTER)", clients, c -> c.results.event(EventKind.MOVED, Phase.AFTER));
        compare("Topology changes", clients, c -> c.results.event(EventKind.TOPOLOGY_CHANGED, all));
        compare("Disconnects", clients, c -> c.results.event(EventKind.DISCONNECTED, all));
        compare("Failed reconnects", clients, c -> c.results.event(EventKind.RECONNECT_FAILED, all));
        compare("Probe completed (all phases)", clients, c -> c.results.probe(ProbeResult.COMPLETED, all));
        boolean[] moved = run.migration.movedSlots();

        StringBuilder routing = new StringBuilder(String.format("  %-46s", "Seconds from SMIGRATED to routing switch"));
        for (TestClient client : clients) {
            routing.append(client.results.routingSwitchedAt < 0 || run.migration.smigratedAt < 0 ? String.format(" %14s", "-")
                    : String.format(" %14.3f", client.results.routingSwitchedAt - run.migration.smigratedAt));
        }
        out.println(routing);

        StringBuilder applied = new StringBuilder(String.format("  %-46s", "Own SMIGRATED received to topology applied (s)"));
        for (TestClient client : clients) {
            ClientResults r = client.results;
            applied.append(r.routingSwitchedAt < 0 || r.smigratedReceivedAt < 0 ? String.format(" %14s", "-")
                    : String.format(" %14.3f", r.routingSwitchedAt - r.smigratedReceivedAt));
        }
        out.println(applied);

        StringBuilder refresh = new StringBuilder(String.format("  %-46s", "Seconds from SMIGRATED to topology change"));
        for (TestClient client : clients) {
            refresh.append(client.results.topologyChangedAt < 0 || run.migration.smigratedAt < 0 ? String.format(" %14s", "-")
                    : String.format(" %14.3f", client.results.topologyChangedAt - run.migration.smigratedAt));
        }
        out.println(refresh);

        if (run.options.syncWorkload) {
            compare("Sync errors, all slots (from SMIGRATING)", clients, c -> c.results.sync.errors(null, false, migration));
            compareRate("Sync error rate, all slots", clients, c -> c.results.sync.errorRate(null, false, migration));
        }
        compare("Async errors, all slots (from SMIGRATING)", clients, c -> c.results.async.errors(null, false, migration));
        compareRate("Async error rate, all slots", clients, c -> c.results.async.errorRate(null, false, migration));

        if (moved != null) {
            if (run.options.syncWorkload) {
                compare("Sync errors, moved slots", clients, c -> c.results.sync.errors(moved, true, migration));
                compareRate("Sync error rate, moved slots", clients, c -> c.results.sync.errorRate(moved, true, migration));
                compare("Sync connection errors, moved slots", clients,
                        c -> c.results.sync.count(Outcome.CONNECTION_ERROR, moved, true, migration));
            }
            compare("Async errors, moved slots", clients, c -> c.results.async.errors(moved, true, migration));
            compareRate("Async error rate, moved slots", clients, c -> c.results.async.errorRate(moved, true, migration));
            compare("Async timeouts, moved slots", clients,
                    c -> c.results.async.count(Outcome.TIMEOUT, moved, true, migration));
            compare("Async connection errors, moved slots", clients,
                    c -> c.results.async.count(Outcome.CONNECTION_ERROR, moved, true, migration));
            if (run.options.syncWorkload) {
                compare("Sync errors, other slots", clients, c -> c.results.sync.errors(moved, false, migration));
            }
            compare("Async errors, other slots", clients, c -> c.results.async.errors(moved, false, migration));
        }

        if (moved != null && !run.options.spreadWorkload) {
            printBenefit(clients, moved, migration);
        }
    }

    /**
     * The moved shard under the fixed-rate workload, from SMIGRATING on: what the application sees with and without maintenance
     * notifications.
     */
    private void printBenefit(List<TestClient> clients, boolean[] moved, Phase[] migration) {

        String source = run.migration.migrations.isEmpty() ? null : run.migration.migrations.get(0)[0];
        String destination = run.migration.migrations.isEmpty() ? null : run.migration.migrations.get(0)[1];
        Shard movedShard = null;
        for (Shard shard : run.fixture.shards) {
            if (shard.moved(moved)) {
                movedShard = shard;
                break;
            }
        }
        Shard shard = movedShard;

        out.println();
        out.println("######## Moved shard, async at " + run.options.ratePerShard + " SET/s, from SMIGRATING on ########");
        StringBuilder header = new StringBuilder(String.format("  %-52s", ""));
        for (TestClient client : clients) {
            header.append(String.format(" %14s", client.name));
        }
        out.println(header);

        compareWide("Failed commands", clients, c -> c.results.failed(moved, true, migration));
        compareWide("  timeouts", clients, c -> c.results.count(moved, true, Outcome.TIMEOUT, migration));
        compareWide("  connection errors", clients, c -> c.results.count(moved, true, Outcome.CONNECTION_ERROR, migration));
        compareWide("  other errors", clients, c -> c.results.count(moved, true, Outcome.REDIRECT_EXHAUSTED, migration)
                + c.results.count(moved, true, Outcome.COMMAND_ERROR, migration));
        compareWide("Completed, but slower than the timeout", clients, c -> c.results.slow(moved, true, migration));
        compareSeconds("Longest time without a successful reply (s)", clients, c -> c.results.longestGap(moved, true));
        compareWide("Latency, median (ms)", clients, c -> c.results.latency(moved, 0.5));
        compareWide("Latency, 99th percentile (ms)", clients, c -> c.results.latency(moved, 0.99));
        compareWide("Latency, maximum (ms)", clients, c -> c.results.latency(moved, 1));

        if (shard != null && run.migration.smigratedAt >= 0) {
            compareSeconds("Seconds from SMIGRATED to first command on destination", clients, c -> {
                Served served = c.results.served(shard, destination);
                return served == null ? -1 : served.firstSentAt() - run.migration.smigratedAt;
            });
            compareSeconds("Last command served by the source (s after SMIGRATED)", clients, c -> {
                Served served = c.results.served(shard, source);
                return served == null ? -1 : served.lastSentAt() - run.migration.smigratedAt;
            });
            compareWide("Commands served by the source after SMIGRATED", clients, c -> {
                Served served = c.results.served(shard, source);
                return served == null ? 0 : served.afterSmigrated.sum();
            });
        }

        compareWide("Other shards: failed commands", clients, c -> c.results.failed(moved, false, migration));
        compareWide("  timeouts", clients, c -> c.results.count(moved, false, Outcome.TIMEOUT, migration));
        compareWide("  connection errors", clients, c -> c.results.count(moved, false, Outcome.CONNECTION_ERROR, migration));
        compareSeconds("Other shards: longest time without a reply (s)", clients, c -> c.results.longestGap(moved, false));
    }

    private static void compareWide(String label, List<TestClient> clients, ToLongFunction<TestClient> value) {

        StringBuilder line = new StringBuilder(String.format("  %-52s", label));
        for (TestClient client : clients) {
            long result = value.applyAsLong(client);
            line.append(result < 0 ? String.format(" %14s", "-") : String.format(" %14d", result));
        }
        out.println(line);
    }

    private static void compareSeconds(String label, List<TestClient> clients, ToDoubleFunction<TestClient> value) {

        StringBuilder line = new StringBuilder(String.format("  %-52s", label));
        for (TestClient client : clients) {
            double result = value.applyAsDouble(client);
            line.append(Double.isNaN(result) || result == -1 ? String.format(" %14s", "-") : String.format(" %14.3f", result));
        }
        out.println(line);
    }

    private static void compareRate(String label, List<TestClient> clients, ToDoubleFunction<TestClient> value) {

        StringBuilder line = new StringBuilder(String.format("  %-46s", label));
        for (TestClient client : clients) {
            line.append(String.format(" %13.4f%%", value.applyAsDouble(client) * 100));
        }
        out.println(line);
    }

    private static void compare(String label, List<TestClient> clients, ToLongFunction<TestClient> value) {

        StringBuilder line = new StringBuilder(String.format("  %-46s", label));
        for (TestClient client : clients) {
            line.append(String.format(" %14d", value.applyAsLong(client)));
        }
        out.println(line);
    }

    /**
     * Evaluates the expectations. A check is {@code INCONCLUSIVE} ({@code null}) if the run did not produce the data it needs.
     */
    void printChecks(TestClient on, List<TestClient> controls) {

        Phase[] all = Phase.values();
        Phase[] migration = { Phase.MIGRATING, Phase.REFRESHING, Phase.AFTER };
        boolean migrated = on.results.pushCopies("SMIGRATING") > 0 && on.results.pushCopies("SMIGRATED") > 0;
        boolean refreshed = run.migration.phase() == Phase.AFTER;

        out.println();
        out.println("######## Checks ########");

        check("Migration observed: SCH-ON received SMIGRATING and SMIGRATED", migrated, "SMIGRATING copies="
                + on.results.pushCopies("SMIGRATING") + ", SMIGRATED copies=" + on.results.pushCopies("SMIGRATED"));

        long baseline = on.results.probe(ProbeResult.TIMED_OUT, Phase.BEFORE);
        long baselineCompleted = on.results.probe(ProbeResult.COMPLETED, Phase.BEFORE);
        for (TestClient control : controls) {
            baseline += control.results.probe(ProbeResult.TIMED_OUT, Phase.BEFORE);
            baselineCompleted += control.results.probe(ProbeResult.COMPLETED, Phase.BEFORE);
        }
        check("Baseline: blocking probe times out before the migration (all clients)",
                baseline + baselineCompleted == 0 ? null : baselineCompleted == 0,
                "timed out=" + baseline + ", completed=" + baselineCompleted);

        long relaxedProbes = on.results.probe(ProbeResult.COMPLETED, Phase.MIGRATING, Phase.REFRESHING);
        check("Relaxation: SCH-ON blocking probe completes during the migration", migrated ? relaxedProbes > 0 : null,
                "completed=" + relaxedProbes + ", timed out="
                        + on.results.probe(ProbeResult.TIMED_OUT, Phase.MIGRATING, Phase.REFRESHING));

        String switched = on.results.routingSwitchedAt < 0 ? "never"
                : String.format("%.3f s after SMIGRATED", on.results.routingSwitchedAt - run.migration.smigratedAt);
        String destinations = "notifications with known destinations=" + on.results.knownDestinations.sum()
                + ", with an unknown one=" + on.results.unknownDestinations.sum();

        // SCH-ON has no adaptive or periodic refresh, so every refresh it runs comes from a notification
        if (on.results.unknownDestinations.sum() == 0) {

            // every destination is a master of the topology: the slots are moved in place
            check("Routing: SCH-ON switched the migrated slots after SMIGRATED", migrated
                    ? on.results.routingSwitchedAt >= 0 && on.results.routingSwitchedAt - run.migration.smigratedAt < 0.1
                    : null, switched);
            check("In place: SCH-ON ran no topology refresh after SMIGRATED", migrated ? on.results.refreshes.sum() == 0 : null,
                    "refreshes=" + on.results.refreshes.sum() + ", " + destinations);
        } else {

            // a destination is not in the topology: it is loaded from the destinations, without a full refresh
            double started = on.results.seededRefreshStartedAt;
            check("Seeded: SCH-ON loaded the topology from the migration destinations", on.results.seededRefreshes.sum() > 0,
                    "completed=" + on.results.seededRefreshes.sum() + ", " + destinations);
            check("Seeded: SCH-ON ran no full topology refresh after SMIGRATED", on.results.fullRefreshes.sum() == 0,
                    "full refreshes=" + on.results.fullRefreshes.sum());
            check("Routing: SCH-ON switched the migrated slots after the refresh from the destinations started",
                    started >= 0 && on.results.routingSwitchedAt >= started, switched + (started < 0 ? ", no such refresh"
                            : String.format(", refresh started %.3f s after SMIGRATED", started - run.migration.smigratedAt)));
        }

        StringBuilder wrong = new StringBuilder();
        int checkedSlots = 0;
        for (String[] moved : run.migration.migrations) {
            for (int slot : slotBounds(moved[2])) {
                RedisClusterNode owner = on.client.getPartitions().getPartitionBySlot(slot);
                checkedSlots++;
                if (owner == null || !describe(owner).equals(moved[1])) {
                    wrong.append(" slot ").append(slot).append(" -> ").append(owner == null ? "none" : describe(owner))
                            .append(" (expected ").append(moved[1]).append(")");
                }
            }
        }
        check("Routing: SCH-ON routes the migrated slots to the SMIGRATED destination",
                refreshed && checkedSlots > 0 ? wrong.length() == 0 : null,
                "slots checked=" + checkedSlots + (wrong.length() == 0 ? "" : "," + abbreviate(wrong.toString(), 200)));

        long onMoved = on.results.event(EventKind.MOVED, all);
        check("Routing: SCH-ON sees no MOVED after its topology refresh",
                refreshed ? on.results.event(EventKind.MOVED, Phase.AFTER) == 0 : null,
                "MOVED in AFTER=" + on.results.event(EventKind.MOVED, Phase.AFTER) + ", in REFRESHING="
                        + on.results.event(EventKind.MOVED, Phase.REFRESHING) + ", in MIGRATING="
                        + on.results.event(EventKind.MOVED, Phase.MIGRATING));

        for (TestClient control : controls) {

            long copies = control.results.pushCopies("SMIGRATING") + control.results.pushCopies("SMIGRATED");
            check("Control: " + control.name + " received no maintenance notifications", copies == 0, "copies=" + copies);

            check("Relaxation: " + control.name + " blocking probe never completes",
                    migrated ? control.results.probe(ProbeResult.COMPLETED, all) == 0 : null,
                    "completed=" + control.results.probe(ProbeResult.COMPLETED, all));

            long moved = control.results.event(EventKind.MOVED, all);
            long errors = control.results.errors(migration);

            // a control that cannot reach the source any more gets errors instead of MOVED
            check("Routing: " + control.name + " is disrupted by the migration (MOVED redirections or errors)",
                    migrated ? moved + errors > 0 : null, "MOVED=" + moved + ", errors=" + errors + ", failed reconnects="
                            + control.results.event(EventKind.RECONNECT_FAILED, all));

            check("Routing: SCH-ON sees fewer MOVED than " + control.name,
                    !migrated || onMoved + moved == 0 ? null : onMoved < moved,
                    on.name + "=" + onMoved + ", " + control.name + "=" + moved);

            boolean[] movedSlots = run.migration.movedSlots();
            if (run.options.syncWorkload) {
                checkErrorRate("sync", on, on.results.sync, control, control.results.sync, migrated, movedSlots, migration);
            }
            checkErrorRate("async", on, on.results.async, control, control.results.async, migrated, movedSlots, migration);
        }

        out.println(failedChecks == 0 ? "No check failed." : failedChecks + " check(s) FAILED.");
    }

    private void checkErrorRate(String api, TestClient on, SlotStats onStats, TestClient control, SlotStats controlStats,
            boolean migrated, boolean[] moved, Phase[] migration) {

        long onErrors = onStats.errors(moved, true, migration);
        long controlErrors = controlStats.errors(moved, true, migration);
        double onRate = onStats.errorRate(moved, true, migration);
        double controlRate = controlStats.errorRate(moved, true, migration);

        // rates within 10 % of each other are not a measurable difference
        boolean comparable = migrated && onErrors + controlErrors > 0
                && Math.abs(onRate - controlRate) > 0.1 * Math.max(onRate, controlRate);

        check("Errors: SCH-ON " + api + " error rate on " + (moved == null ? "all" : "moved") + " slots is lower than "
                + control.name, comparable ? onRate < controlRate : null,
                String.format("%s=%d (%.4f%%), %s=%d (%.4f%%)", on.name, onErrors, onRate * 100, control.name, controlErrors,
                        controlRate * 100));
    }

    private void check(String name, Boolean passed, String detail) {

        String result = passed == null ? "INCONCLUSIVE" : passed ? "PASS" : "FAIL";

        if (Boolean.FALSE.equals(passed)) {
            failedChecks++;
        }

        out.printf("  %-12s %s  [%s]%n", result, name, detail);
    }

    private static <E extends Enum<E>> void printTable(E[] columns, Map<Phase, Map<E, LongAdder>> rows) {

        StringBuilder header = new StringBuilder(String.format("  %-11s", "phase"));
        for (E column : columns) {
            header.append(String.format(" %18s", column));
        }
        out.println(header);

        for (Phase row : Phase.values()) {
            StringBuilder line = new StringBuilder(String.format("  %-11s", row));
            for (E column : columns) {
                line.append(String.format(" %18d", rows.get(row).get(column).sum()));
            }
            out.println(line);
        }
    }

    private void printClient(TestClient client) {

        out.println();
        out.println("######## " + client.name + " (maintenance notifications " + (client.maintenance ? "on" : "off")
                + ", adaptive refresh " + (client.adaptive ? "on" : "off") + ") ########");

        out.println("Push notifications (copies received on node connections):");
        new TreeMap<>(client.results.pushes).forEach((key, count) -> out.printf("  %-28s %d%n", key, count.sum()));

        boolean[] moved = run.migration.movedSlots();

        if (run.options.syncWorkload) {
            out.println("Sync workload, all slots (one SET + GET per iteration):");
            printTable(Outcome.values(), client.results.sync.table(null, false));
        }
        out.println("Async workload, all slots:");
        printTable(Outcome.values(), client.results.async.table(null, false));

        if (moved != null) {
            if (run.options.syncWorkload) {
                out.println("Sync workload, moved slots only:");
                printTable(Outcome.values(), client.results.sync.table(moved, true));
            }
            out.println("Async workload, moved slots only:");
            printTable(Outcome.values(), client.results.async.table(moved, true));
        }

        if (!run.options.spreadWorkload) {
            printShards(client, moved);
        }

        out.println("Cluster and connection events:");
        printTable(EventKind.values(), client.results.events);

        out.println("Blocking probe per master (COMPLETED = timeouts relaxed, TIMED_OUT = normal timeouts):");
        new TreeMap<>(client.results.probes).forEach((node, counts) -> {
            out.println("  " + node);
            printTable(ProbeResult.values(), counts);
        });

        if (!client.results.errorSamples.isEmpty()) {
            out.println("Error samples (count, first - last second, phase, type, message):");
            new TreeMap<>(client.results.errorSamples).forEach((key, count) -> out.printf("  %6d x  %7.1f - %7.1f  %s%n",
                    count.sum(), client.results.errorTimes.get(key)[0], client.results.errorTimes.get(key)[1], key));
        }

        out.println("Topology now:");
        printTopology(client);
    }

    /**
     * One line per shard: the fixed-rate workload from SMIGRATING on, and which nodes served it.
     */
    private void printShards(TestClient client, boolean[] moved) {

        Phase[] migration = { Phase.MIGRATING, Phase.REFRESHING, Phase.AFTER };
        ShardStats[] stats = client.results.shardStats;

        out.println("Async workload per shard, " + run.options.ratePerShard + " SET/s each, from SMIGRATING on"
                + " (slow = completed after more than the timeout; gap = longest time without a successful reply):");
        out.printf("  %-5s %-13s %-22s %8s %8s %8s %8s %8s %7s %11s  %s%n", "shard", "slots", "node at start", "OK", "timeout",
                "conn err", "other", "slow", "gap s", "gap before", "served by (commands)");

        for (Shard shard : run.fixture.shards) {

            if (shard.index >= stats.length) {
                continue;
            }

            ShardStats s = stats[shard.index];
            StringBuilder served = new StringBuilder();
            new TreeMap<>(s.servedBy).forEach((node, by) -> served.append(served.length() == 0 ? "" : ", ").append(node)
                    .append(" (").append(by.commands.sum()).append(")"));

            out.printf("  %-5s %-13s %-22s %8d %8d %8d %8d %8d %7s %11.3f  %s%n", shard.index + (shard.moved(moved) ? "*" : ""),
                    shard.slots(), shard.node, s.count(Outcome.OK, migration), s.count(Outcome.TIMEOUT, migration),
                    s.count(Outcome.CONNECTION_ERROR, migration),
                    s.count(Outcome.REDIRECT_EXHAUSTED, migration) + s.count(Outcome.COMMAND_ERROR, migration),
                    s.slow(migration), s.longestGap() < 0 ? "-" : String.format("%.3f", s.longestGap()), s.longestGapBefore(),
                    served);
        }

        out.println("  * moved shard. Failed before SMIGRATING: " + client.results.failed(null, false, Phase.BEFORE)
                + (client.results.unanswered > 0 ? ". Commands without a result at the end: " + client.results.unanswered
                        : ""));
    }

    void printTopology(TestClient client) {

        for (RedisClusterNode node : client.client.getPartitions()) {
            if (node.is(RedisClusterNode.NodeFlag.UPSTREAM)) {
                out.printf("  %-60s %5d slots%n", describe(node), node.getSlots().size());
            }
        }
    }

}
