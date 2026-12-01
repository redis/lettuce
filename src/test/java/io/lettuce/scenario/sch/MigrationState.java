/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.abbreviate;
import static io.lettuce.scenario.sch.Support.probeKeyForSlot;
import static io.lettuce.scenario.sch.Support.slotBounds;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import io.lettuce.core.cluster.SlotHash;
import io.lettuce.core.codec.StringCodec;

/**
 * What the run knows about the migration: the current {@link Phase} and what the {@code SMIGRATING} / {@code SMIGRATED}
 * notifications received by {@code SCH-ON} said.
 */
final class MigrationState {

    private final Trace trace;

    private final Timeline timeline;

    private final AtomicReference<Phase> phase = new AtomicReference<>(Phase.BEFORE);

    // highest sequence id of a notification that moved the phase
    final AtomicLong lastSeqId = new AtomicLong(Long.MIN_VALUE);

    // { source, destination, slots } of every SMIGRATED entry
    final List<String[]> migrations = new CopyOnWriteArrayList<>();

    // a probe key in a migrated slot, once known
    volatile String migratedKey;

    // seconds since start of the first SMIGRATING / SMIGRATED, or -1
    volatile double smigratingAt = -1;

    volatile double smigratedAt = -1;

    MigrationState(Trace trace, Timeline timeline) {
        this.trace = trace;
        this.timeline = timeline;
    }

    Phase phase() {
        return phase.get();
    }

    /**
     * @return the slots named by the {@code SMIGRATED} notifications seen so far, or {@code null} if there are none
     */
    boolean[] movedSlots() {

        if (migrations.isEmpty()) {
            return null;
        }

        boolean[] moved = new boolean[SlotHash.SLOT_COUNT];
        for (String[] migration : migrations) {
            int[] bounds = slotBounds(migration[2]);
            for (int i = 0; i + 1 < bounds.length; i += 2) {
                for (int slot = Math.max(0, bounds[i]); slot <= bounds[i + 1] && slot < SlotHash.SLOT_COUNT; slot++) {
                    moved[slot] = true;
                }
            }
        }
        return moved;
    }

    /**
     * @return { source, destination, slots } of every entry of a {@code SMIGRATED} notification
     */
    static List<String[]> entries(List<Object> content) {

        List<String[]> entries = new ArrayList<>();

        if (content.size() < 3 || !(content.get(2) instanceof List)) {
            return entries;
        }

        for (Object entry : (List<?>) content.get(2)) {

            if (!(entry instanceof List) || ((List<?>) entry).size() != 3) {
                continue;
            }

            String[] migration = new String[3];
            for (int i = 0; i < 3; i++) {
                Object value = ((List<?>) entry).get(i);
                migration[i] = value instanceof ByteBuffer ? StringCodec.UTF8.decodeKey(((ByteBuffer) value).duplicate())
                        : String.valueOf(value);
            }
            entries.add(migration);
        }

        return entries;
    }

    /**
     * Records source, destination and slots of every entry of a {@code SMIGRATED} notification.
     */
    void recordMigrations(List<Object> content) {

        for (String[] migration : entries(content)) {

            migrations.add(migration);
            trace.emit(trace.event("migration").put("source", migration[0]).put("destination", migration[1]).put("slots",
                    migration[2]));
            timeline.add("SMIGRATED " + migration[0] + " -> " + migration[1] + " slots " + abbreviate(migration[2], 60));

            int[] bounds = slotBounds(migration[2]);
            if (migratedKey == null && bounds.length > 0) {
                migratedKey = probeKeyForSlot(bounds[0]);
            }
        }
    }

    /**
     * Moves to a phase if the run is in one of the expected phases.
     *
     * @return whether the phase changed
     */
    boolean transition(Phase to, String reason, Phase... from) {

        for (Phase expected : from) {
            if (phase.compareAndSet(expected, to)) {
                trace.emit(trace.event("phase").put("from", expected.name()).put("to", to.name()).put("reason", reason));
                timeline.add(expected + " -> " + to + "  (" + reason + ")");
                return true;
            }
        }

        return false;
    }

}
