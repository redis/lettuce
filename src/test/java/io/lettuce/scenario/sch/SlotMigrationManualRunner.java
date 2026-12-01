/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.out;
import static io.lettuce.scenario.sch.Support.sleep;
import static io.lettuce.scenario.sch.Support.startThread;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.RedisURI;

/**
 * Check of slot-migration handling ({@code SMIGRATING} / {@code SMIGRATED}) against a real server with the OSS Cluster API
 * enabled. It runs a load, migrates slots, and prints statistics and checks.
 * <p>
 * Where to look:
 * <ul>
 * <li>{@link TestEnvironment}: which database is used and how the migration is triggered ({@link MigrationScenario},
 * {@link FaultInjector}),</li>
 * <li>{@link TestClient}: the three clients that run side by side. {@code SCH-ON} has maintenance notifications and no adaptive
 * refresh, {@code SCH-ON-ADAPT} has both, {@code SCH-OFF-ADAPT} is the control without notifications. Periodic refresh is off
 * for all,</li>
 * <li>{@link LoadFixture} and {@link Workload}: the keys and the load each client generates,</li>
 * <li>{@link ClientObserver}: what is tracked per client and through which public API,</li>
 * <li>{@link EnvironmentProbes}: what the server itself answers during the migration, independent of the clients,</li>
 * <li>{@link Report}: statistics per {@link Phase} and the checks; {@link Trace}: the same events as a file for the timeline
 * viewer.</li>
 * </ul>
 * The exit code is 1 if a check failed, 2 if the environment is not available. System properties: {@code endpoint}
 * (re-single-shard-oss-cluster), {@code effect}, {@code trigger}, {@code warmupSeconds} (20), {@code settleSeconds} (40),
 * {@code restore} (true), {@code teardown} (true), {@code connections} (4, per client), {@code rate} (50, commands per second
 * and shard), {@code workload} (shard; {@code spread} runs the closed-loop load over {@code keys} keys), {@code sync} (false;
 * adds the synchronous workload), {@code keys} (2000), {@code pauseMillis} (2), {@code timeoutMillis} (500),
 * {@code relaxedMillis} (10000), {@code blockSeconds} (2), {@code durationSeconds} (manual mode, 0 = until stopped),
 * {@code trace}.
 */
public class SlotMigrationManualRunner {

    private final RunContext run;

    private final Report report;

    private SlotMigrationManualRunner(RunContext run) {
        this.run = run;
        this.report = new Report(run);
    }

    public static void main(String[] args) throws Exception {

        RunContext run = new RunContext();
        TestEnvironment environment = TestEnvironment.resolve(args, run);

        if (environment == null) {
            System.exit(2);
            return;
        }

        int failed = new SlotMigrationManualRunner(run).run(environment.uri, environment.scenario);
        System.exit(failed == 0 ? 0 : 1);
    }

    /**
     * @param scenario how to trigger the migration, or {@code null} to wait for a migration triggered by hand
     * @return the number of failed checks
     */
    private int run(RedisURI uri, MigrationScenario scenario) throws Exception {

        RunOptions options = run.options;

        TestClient on = new TestClient(run, "SCH-ON", true, false);
        List<TestClient> controls = new ArrayList<>();
        controls.add(new TestClient(run, "SCH-OFF-ADAPT", false, true));
        List<TestClient> clients = new ArrayList<>();
        clients.add(on);
        clients.add(new TestClient(run, "SCH-ON-ADAPT", true, true));
        clients.addAll(controls);

        run.trace.open();
        traceRun(uri, clients);
        if (scenario != null) {
            describeDatabase(scenario.bdbId());
        }

        try {
            for (TestClient client : clients) {
                client.start(uri);
            }

            out.printf("Running against %s:%d: %d clients, %s, timeout %d ms, relaxed +%d ms, BLPOP %d s%n", uri.getHost(),
                    uri.getPort(), clients.size(),
                    options.spreadWorkload ? "closed-loop async load over " + options.keyCount + " keys"
                            : "async load at " + options.ratePerShard + " SET/s per shard",
                    options.timeout.toMillis(), options.relaxed.toMillis(), options.blockSeconds);
            out.println("Topology at start:");
            report.printTopology(on);

            run.environment.start(uri, on.client.getPartitions());

            AtomicBoolean probing = new AtomicBoolean(Boolean.getBoolean("refreshProbe"));
            if (probing.get()) {
                // times plain topology refreshes of every client before the migration is triggered
                startThread("refresh-probe", () -> {
                    while (run.running.get() && probing.get()) {
                        sleep(3000);
                        for (TestClient client : clients) {
                            if (probing.get()) {
                                client.client.refreshPartitionsAsync();
                            }
                        }
                    }
                });
            }

            if (scenario != null) {
                sleep(TimeUnit.SECONDS.toMillis(Long.getLong("warmupSeconds", 20)));
                probing.set(false);
                run.trace.emit(run.trace.event("control").put("name", "trigger-requested").put("detail",
                        scenario.getClass().getSimpleName()));
                scenario.trigger();
                run.trace.emit(run.trace.event("control").put("name", "trigger-completed"));
                sleep(TimeUnit.SECONDS.toMillis(Long.getLong("settleSeconds", 40)));
            } else {
                out.println("Trigger the slot migration now. Enter = snapshot, q + Enter = stop.");
                awaitStop(Long.getLong("durationSeconds", 0), clients);
            }
        } finally {
            run.running.set(false);
            run.loadStoppedAt = run.clock.seconds();
            run.trace.emit(run.trace.event("control").put("name", "load-stopped"));
            for (TestClient client : clients) {
                client.join();
            }
            traceResults(clients);
            run.trace.close();

            try {
                out.println();
                out.println("================ FINAL ================");
                report.printStatistics(clients);
                report.printChecks(on, controls);
            } finally {
                for (TestClient client : clients) {
                    client.close();
                }
                run.environment.close();
                if (scenario != null) {
                    scenario.cleanup();
                }
            }
        }

        return report.failedChecks();
    }

    private void awaitStop(long durationSeconds, List<TestClient> clients) throws IOException, InterruptedException {

        long deadline = durationSeconds > 0 ? System.nanoTime() + TimeUnit.SECONDS.toNanos(durationSeconds) : Long.MAX_VALUE;
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));

        while (System.nanoTime() < deadline) {

            if (!in.ready()) {
                Thread.sleep(200);
                continue;
            }

            String line = in.readLine();
            if (line == null || "q".equalsIgnoreCase(line.trim())) {
                return;
            }

            out.println("---------------- snapshot ----------------");
            report.printStatistics(clients);
        }
    }

    // ---- trace of the run ---------------------------------------------------------------------------------------------

    private void traceRun(RedisURI uri, List<TestClient> clients) {

        RunOptions options = run.options;
        ObjectNode event = run.trace.event("run").put("startedAt", Instant.now().toString()).put("scenario", Trace.scenario())
                .put("runId", run.trace.runId).put("host", uri.getHost()).put("port", uri.getPort())
                .put("timeoutMs", options.timeout.toMillis()).put("relaxedMs", options.relaxed.toMillis())
                .put("blockSeconds", options.blockSeconds).put("connections", options.connectionCount)
                .put("rate", options.spreadWorkload ? 0 : options.ratePerShard)
                .put("workload", options.spreadWorkload ? "spread" : "shard").put("bucketMs", SlotStats.BUCKET_MILLIS);
        ArrayNode list = event.putArray("clients");
        for (TestClient client : clients) {
            list.addObject().put("name", client.name).put("maintenance", client.maintenance).put("adaptive", client.adaptive);
        }
        run.trace.emit(event);
    }

    /**
     * Reads the shards of the database for the trace and for the load fixture.
     */
    private void describeDatabase(String bdbId) {

        try {
            ObjectNode database = run.trace.event("database").put("bdbId", bdbId);
            FaultInjector.describeShards(bdbId, database);
            run.trace.emit(database);
            run.fixture.useDatabaseShards(database.path("shards"));
        } catch (RuntimeException e) {
            out.println("Cannot read the shards of database " + bdbId + ": " + e);
        }
    }

    /**
     * Writes the buckets of successful iterations and the per-shard results of every client.
     */
    private void traceResults(List<TestClient> clients) {

        if (!run.trace.enabled()) {
            return;
        }

        int buckets = (int) Math.min(SlotStats.BUCKETS, (long) (run.clock.seconds() * 1000) / SlotStats.BUCKET_MILLIS + 1);

        for (TestClient client : clients) {
            if (run.options.syncWorkload) {
                run.trace.emit(okBuckets(client.name, "sync", client.results.sync, buckets));
            }
            run.trace.emit(okBuckets(client.name, "async", client.results.async, buckets));
        }

        if (!run.options.spreadWorkload) {
            boolean[] moved = run.migration.movedSlots();
            for (TestClient client : clients) {
                client.results.traceShards(moved);
            }
        }
    }

    private ObjectNode okBuckets(String client, String api, SlotStats stats, int buckets) {

        ObjectNode node = run.trace.event("ok").put("client", client).put("api", api);
        ArrayNode counts = node.putArray("counts");
        ArrayNode slowest = node.putArray("maxMs");

        for (int i = 0; i < buckets; i++) {
            counts.add(stats.okByBucket.get(i));
            slowest.add(stats.maxMillisByBucket.get(i));
        }
        return node;
    }

}
