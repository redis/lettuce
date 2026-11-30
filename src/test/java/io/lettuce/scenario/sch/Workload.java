/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.abbreviate;
import static io.lettuce.scenario.sch.Support.await;
import static io.lettuce.scenario.sch.Support.classify;
import static io.lettuce.scenario.sch.Support.counters;
import static io.lettuce.scenario.sch.Support.describe;
import static io.lettuce.scenario.sch.Support.probeKeyForSlot;
import static io.lettuce.scenario.sch.Support.sleep;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.locks.LockSupport;

import io.lettuce.core.KeyValue;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.cluster.SlotHash;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import io.lettuce.core.cluster.api.async.RedisAdvancedClusterAsyncCommands;
import io.lettuce.core.cluster.api.sync.RedisAdvancedClusterCommands;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;

/**
 * The load one client generates. All of it goes through the public API.
 * <ul>
 * <li>{@link #fixedRate}: the default. {@code rate} async {@code SET} commands per second to every shard on the keys of the
 * {@link LoadFixture}, sent whether or not earlier commands were answered,</li>
 * <li>{@link #closedLoopAsync} ({@code -Dworkload=spread}) and {@link #closedLoopSync} ({@code -Dsync=true}): one {@code SET} +
 * {@code GET} per iteration over {@code keys} keys named {@code smig:<thread>:<n>}, each iteration waiting for the previous
 * one,</li>
 * <li>{@link #blockingProbe}: one {@code BLPOP} per master on an empty list, which shows whether timeouts are relaxed.</li>
 * </ul>
 */
final class Workload {

    private final RunContext run;

    private final String name;

    private final ClientResults results;

    // fixed-rate commands without a result yet
    private final AtomicLong outstanding = new AtomicLong();

    Workload(RunContext run, String name, ClientResults results) {
        this.run = run;
        this.name = name;
        this.results = results;
    }

    /**
     * Sends {@code SET} commands at a fixed rate: every round one command to every shard, on the next of its keys. The next
     * round does not wait for the replies, so a shard that does not answer accumulates failed commands in proportion to the
     * time it is unavailable.
     */
    void fixedRate(StatefulRedisClusterConnection<String, String> connection) {

        RedisAdvancedClusterAsyncCommands<String, String> commands = connection.async();
        ShardStats[] stats = results.shardStats;
        long periodNanos = TimeUnit.SECONDS.toNanos(1) / Math.max(1, run.options.ratePerShard);
        long next = System.nanoTime();
        long round = 0;

        while (run.running.get()) {

            for (Shard shard : run.fixture.shards) {
                send(commands, shard, shard.keys[(int) (round % shard.keys.length)], stats[shard.index]);
            }
            round++;

            next += periodNanos;
            long wait = next - System.nanoTime();
            if (wait > 0) {
                LockSupport.parkNanos(wait);
            }
        }

        long deadline = System.nanoTime() + run.options.timeout.toNanos() + TimeUnit.SECONDS.toNanos(3);
        while (outstanding.get() > 0 && System.nanoTime() < deadline) {
            sleep(20);
        }
        results.unanswered = outstanding.get();
    }

    private void send(RedisAdvancedClusterAsyncCommands<String, String> commands, Shard shard, String key, ShardStats stats) {

        Phase sentIn = run.migration.phase();
        int slot = SlotHash.getSlot(key);
        long sent = System.nanoTime();
        outstanding.incrementAndGet();

        try {
            commands.set(key, "v").whenComplete((value, error) -> completed(shard, stats, sentIn, slot, sent, error));
        } catch (RuntimeException e) {
            completed(shard, stats, sentIn, slot, sent, e);
        }
    }

    private void completed(Shard shard, ShardStats stats, Phase sentIn, int slot, long sent, Throwable error) {

        outstanding.decrementAndGet();
        Outcome outcome = error == null ? Outcome.OK : classify(error);
        stats.completed(sentIn, outcome, sent);
        results.async.record(sentIn, outcome, slot);

        if (error == null) {
            results.async.completed(sent);
            return;
        }

        sample(sentIn, "async", error);
        run.trace.emit(run.trace.event("error").put("client", name).put("api", "async").put("outcome", outcome.name())
                .put("slot", slot).put("shard", shard.index).put("ms", (System.nanoTime() - sent) / 1_000_000)
                .put("message", abbreviate(error.getClass().getSimpleName() + ": " + error.getMessage(), 160)));
    }

    void closedLoopSync(StatefulRedisClusterConnection<String, String> connection) {

        RedisAdvancedClusterCommands<String, String> commands = connection.sync();
        String prefix = "smig:" + Thread.currentThread().getName() + ":";
        long i = 0;

        while (run.running.get()) {

            String key = prefix + (i++ % run.options.keyCount);
            Phase current = run.migration.phase();
            int slot = SlotHash.getSlot(key);

            long sent = System.nanoTime();

            try {
                commands.set(key, "v");
                commands.get(key);
                results.sync.record(current, Outcome.OK, slot);
                results.sync.completed(sent);
            } catch (Exception e) {
                results.sync.record(current, classify(e), slot);
                sample(current, "sync", e);
                error("sync", classify(e), slot, sent, e);
            }

            sleep(run.options.pauseMillis);
        }
    }

    /**
     * Same load through the async API. The caller waits longer than the relaxed timeout, so a timeout here comes from the
     * connection and not from the caller.
     */
    void closedLoopAsync(StatefulRedisClusterConnection<String, String> connection) {

        RedisAdvancedClusterAsyncCommands<String, String> commands = connection.async();
        String prefix = "smig:" + Thread.currentThread().getName() + ":";
        long awaitMillis = run.options.timeout.toMillis() + run.options.relaxed.toMillis() + 2000;
        long i = 0;

        while (run.running.get()) {

            String key = prefix + (i++ % run.options.keyCount);
            Phase current = run.migration.phase();
            int slot = SlotHash.getSlot(key);

            long sent = System.nanoTime();

            try {
                commands.set(key, "v").get(awaitMillis, TimeUnit.MILLISECONDS);
                commands.get(key).get(awaitMillis, TimeUnit.MILLISECONDS);
                results.async.record(current, Outcome.OK, slot);
                results.async.completed(sent);
            } catch (ExecutionException e) {
                results.async.record(current, classify(e.getCause()), slot);
                sample(current, "async", e.getCause());
                error("async", classify(e.getCause()), slot, sent, e.getCause());
            } catch (TimeoutException e) {
                results.async.record(current, Outcome.TIMEOUT, slot);
                sample(current, "async", e);
                error("async", Outcome.TIMEOUT, slot, sent, e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }

            sleep(run.options.pauseMillis);
        }
    }

    private void error(String api, Outcome outcome, int slot, long sentNanos, Throwable e) {

        run.trace.emit(run.trace.event("error").put("client", name).put("api", api).put("outcome", outcome.name())
                .put("slot", slot).put("ms", (System.nanoTime() - sentNanos) / 1_000_000)
                .put("message", abbreviate(e.getClass().getSimpleName() + ": " + e.getMessage(), 160)));
    }

    private void sample(Phase current, String api, Throwable e) {

        String message = String.valueOf(e.getMessage());
        String key = current + " " + api + " " + e.getClass().getSimpleName() + ": "
                + (message.length() > 80 ? message.substring(0, 80) : message);

        if (results.errorSamples.size() < 20 || results.errorSamples.containsKey(key)) {
            double now = run.clock.seconds();
            results.errorSamples.computeIfAbsent(key, k -> new LongAdder()).increment();
            results.errorTimes.computeIfAbsent(key, k -> new double[] { now, now })[1] = now;
        }
    }

    /**
     * Sends one {@code BLPOP} on an empty list to every master. The server answers after {@code blockSeconds}, which is longer
     * than the command timeout: the command times out unless the node connection has relaxed timeouts.
     */
    void blockingProbe(StatefulRedisClusterConnection<String, String> connection) {

        long awaitMillis = TimeUnit.SECONDS.toMillis(run.options.blockSeconds) + run.options.timeout.toMillis()
                + run.options.relaxed.toMillis() + 2000;

        while (run.running.get()) {

            Phase current = run.migration.phase();
            Map<String, RedisFuture<KeyValue<String, String>>> pending = new TreeMap<>();
            Map<String, AtomicReference<Phase>> completedIn = new ConcurrentHashMap<>();

            for (RedisClusterNode node : connection.getPartitions()) {
                if (node.is(RedisClusterNode.NodeFlag.UPSTREAM) && !node.getSlots().isEmpty()) {
                    String key = probeKeyForSlot(node.getSlots().get(0));
                    AtomicReference<Phase> done = new AtomicReference<>(current);
                    RedisFuture<KeyValue<String, String>> future = connection.async().blpop(run.options.blockSeconds, key);

                    // the result reflects the timeouts in force when it became known, not when the command was sent
                    future.whenComplete((value, error) -> done.set(run.migration.phase()));
                    completedIn.put(describe(node), done);
                    pending.put(describe(node), future);
                }
            }

            for (Map.Entry<String, RedisFuture<KeyValue<String, String>>> entry : pending.entrySet()) {
                ProbeResult result = await(entry.getValue(), awaitMillis);
                run.trace.emit(
                        run.trace.event("probe").put("client", name).put("node", entry.getKey()).put("result", result.name()));
                results.probes.computeIfAbsent(entry.getKey(), n -> counters(ProbeResult.class))
                        .get(completedIn.get(entry.getKey()).get()).get(result).increment();
            }

            // let a timed-out BLPOP finish on the server before the next one is queued behind it
            sleep(TimeUnit.SECONDS.toMillis(run.options.blockSeconds) + 500);
        }
    }

}
