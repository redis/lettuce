/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.counters;
import static io.lettuce.scenario.sch.Support.sum;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.LongAdder;

/**
 * Outcome of the fixed-rate workload of one client on one shard.
 */
final class ShardStats {

    // longest run the failures are kept for
    static final int SECONDS = 4 * 60 * 60;

    private final RunContext run;

    // failed commands per outcome, by the second since start in which the failure became known
    final AtomicLongArray[] failedBySecond = new AtomicLongArray[Outcome.values().length];

    // first error message per outcome
    final Map<Outcome, String> messages = new ConcurrentHashMap<>();

    final Map<Phase, Map<Outcome, LongAdder>> outcomes = counters(Outcome.class);

    // completed, but slower than the command timeout
    final LongAdder[] slow = new LongAdder[Phase.values().length];

    // latency of the commands that completed and were sent from SMIGRATING on
    final List<Long> latencyMillis = Collections.synchronizedList(new ArrayList<>());

    // node -> what it served
    final Map<String, Served> servedBy = new ConcurrentHashMap<>();

    double lastOkAt = -1;

    double longestGap;

    double longestGapBefore;

    ShardStats(RunContext run) {
        this.run = run;
        for (int i = 0; i < failedBySecond.length; i++) {
            failedBySecond[i] = new AtomicLongArray(SECONDS);
        }
        for (int i = 0; i < slow.length; i++) {
            slow[i] = new LongAdder();
        }
    }

    synchronized void completed(Phase sentIn, Outcome outcome, long sentNanos) {

        outcomes.get(sentIn).get(outcome).increment();

        if (outcome != Outcome.OK) {
            failedBySecond[outcome.ordinal()].incrementAndGet((int) Math.min(SECONDS - 1, run.clock.seconds()));
            return;
        }

        long latency = System.nanoTime() - sentNanos;
        if (latency > run.options.timeout.toNanos()) {
            slow[sentIn.ordinal()].increment();
        }
        if (sentIn != Phase.BEFORE) {
            latencyMillis.add(latency / 1_000_000);
        }

        double now = run.clock.seconds();
        if (lastOkAt >= 0) {
            if (run.migration.smigratingAt >= 0 && now >= run.migration.smigratingAt) {
                longestGap = Math.max(longestGap, now - lastOkAt);
            } else {
                longestGapBefore = Math.max(longestGapBefore, now - lastOkAt);
            }
        }
        lastOkAt = now;
    }

    long count(Outcome outcome, Phase... phases) {
        return sum(outcomes, outcome, phases);
    }

    long failed(Phase... phases) {

        long total = 0;
        for (Outcome outcome : Outcome.values()) {
            if (outcome != Outcome.OK) {
                total += count(outcome, phases);
            }
        }
        return total;
    }

    long slow(Phase... phases) {

        long total = 0;
        for (Phase phase : phases) {
            total += slow[phase.ordinal()].sum();
        }
        return total;
    }

    /**
     * @return longest time without a successful reply from SMIGRATING on, including the time since the last one
     */
    synchronized double longestGap() {

        if (run.migration.smigratingAt < 0 || lastOkAt < 0) {
            return -1;
        }
        return run.loadStoppedAt < 0 ? longestGap : Math.max(longestGap, run.loadStoppedAt - lastOkAt);
    }

    synchronized double longestGapBefore() {
        return longestGapBefore;
    }

    /**
     * @return latency in milliseconds at the given percentile of the commands sent from SMIGRATING on, or -1
     */
    long latency(double percentile) {

        Long[] sorted;
        synchronized (latencyMillis) {
            sorted = latencyMillis.toArray(new Long[0]);
        }
        if (sorted.length == 0) {
            return -1;
        }
        Arrays.sort(sorted);
        return sorted[(int) Math.min(sorted.length - 1, Math.round(percentile * (sorted.length - 1)))];
    }

}
