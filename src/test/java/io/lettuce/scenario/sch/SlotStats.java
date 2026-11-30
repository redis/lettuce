/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.counters;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.LongAdder;

import io.lettuce.core.cluster.SlotHash;

/**
 * Workload outcomes per phase and hash slot, so that slots that moved can be reported apart from the others.
 */
final class SlotStats {

    // width of one bucket of successful iterations in the trace
    static final int BUCKET_MILLIS = 250;

    static final int BUCKETS = 4 * 60 * 60 * 1000 / BUCKET_MILLIS;

    private final Clock clock;

    final AtomicLongArray okByBucket = new AtomicLongArray(BUCKETS);

    final AtomicLongArray maxMillisByBucket = new AtomicLongArray(BUCKETS);

    final AtomicLongArray[][] bySlot = new AtomicLongArray[Phase.values().length][Outcome.values().length];

    SlotStats(Clock clock) {
        this.clock = clock;
        for (AtomicLongArray[] phase : bySlot) {
            for (int i = 0; i < phase.length; i++) {
                phase[i] = new AtomicLongArray(SlotHash.SLOT_COUNT);
            }
        }
    }

    void record(Phase phase, Outcome outcome, int slot) {
        bySlot[phase.ordinal()][outcome.ordinal()].incrementAndGet(slot);
    }

    /**
     * Counts a successful iteration in the time bucket in which it completed and keeps the slowest one per bucket.
     */
    void completed(long sentNanos) {

        long now = System.nanoTime();
        int bucket = (int) Math.min(BUCKETS - 1, (now - clock.startedAt) / 1_000_000 / BUCKET_MILLIS);
        okByBucket.incrementAndGet(bucket);
        maxMillisByBucket.accumulateAndGet(bucket, (now - sentNanos) / 1_000_000, Math::max);
    }

    /**
     * @param moved the slots that moved, or {@code null} to count all slots
     * @param inMoved whether to count the moved slots or the others; ignored if {@code moved} is {@code null}
     */
    long count(Outcome outcome, boolean[] moved, boolean inMoved, Phase... phases) {

        long total = 0;
        for (Phase phase : phases) {
            AtomicLongArray counts = bySlot[phase.ordinal()][outcome.ordinal()];
            for (int slot = 0; slot < SlotHash.SLOT_COUNT; slot++) {
                if (moved == null || moved[slot] == inMoved) {
                    total += counts.get(slot);
                }
            }
        }
        return total;
    }

    long errors(boolean[] moved, boolean inMoved, Phase... phases) {

        long total = 0;
        for (Outcome outcome : Outcome.values()) {
            if (outcome != Outcome.OK) {
                total += count(outcome, moved, inMoved, phases);
            }
        }
        return total;
    }

    double errorRate(boolean[] moved, boolean inMoved, Phase... phases) {

        long errors = errors(moved, inMoved, phases);
        long total = errors + count(Outcome.OK, moved, inMoved, phases);
        return total == 0 ? 0 : (double) errors / total;
    }

    Map<Phase, Map<Outcome, LongAdder>> table(boolean[] moved, boolean inMoved) {

        Map<Phase, Map<Outcome, LongAdder>> table = counters(Outcome.class);
        for (Phase phase : Phase.values()) {
            for (Outcome outcome : Outcome.values()) {
                table.get(phase).get(outcome).add(count(outcome, moved, inMoved, phase));
            }
        }
        return table;
    }

}
