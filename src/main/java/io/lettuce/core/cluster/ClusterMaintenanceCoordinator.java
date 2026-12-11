/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.cluster;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.function.Function;
import java.util.function.Supplier;

import io.lettuce.core.protocol.MaintenanceAwareComponent;
import io.lettuce.core.protocol.MaintenanceNotification.SlotsMigrated;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;

/**
 * Reacts to the maintenance notifications received on any connection of a {@link RedisClusterClient}.
 * <p>
 * A completed slot migration is announced on every connection. Only the first {@code SMIGRATED} of a sequence id is kept;
 * copies are ignored. Kept events wait until the topology refresh scheduler runs the update, which then covers all of them with
 * one topology update. An event with a sequence id at or below one already covered by an update is ignored. The notification is
 * received on an I/O thread and handled there without blocking, the update runs elsewhere.
 *
 * @since 8.0
 */
class ClusterMaintenanceCoordinator implements MaintenanceAwareComponent {

    private static final InternalLogger logger = InternalLoggerFactory.getInstance(ClusterMaintenanceCoordinator.class);

    // power of two
    private static final int SEEN_SLOTS = 64;

    private final ClusterTopologyRefreshScheduler scheduler;

    private final Function<List<SlotsMigrated>, CompletionStage<?>> applyTopologyUpdate;

    // one instance for all requests, so the scheduler does not add a pending update twice
    private final Supplier<CompletionStage<?>> applyPendingMigrations = this::applyPendingMigrations;

    // last sequence id seen per slot; a sequence id replaces the one SEEN_SLOTS before it
    private final AtomicLongArray seen = new AtomicLongArray(SEEN_SLOTS);

    // events not yet processed, in arrival order
    private final Queue<SlotsMigrated> pendingEvents = new ConcurrentLinkedQueue<>();

    // highest sequence id taken by an update; only touched by the update, which runs one at a time
    private volatile long lastProcessedSeqId = Long.MIN_VALUE;

    /**
     * @param scheduler runs the topology update in turn with the topology refresh
     * @param applyTopologyUpdate applies the slot migrations of notifications, given in the order of their sequence ids, to the
     *        topology
     */
    ClusterMaintenanceCoordinator(ClusterTopologyRefreshScheduler scheduler,
            Function<List<SlotsMigrated>, CompletionStage<?>> applyTopologyUpdate) {

        this.scheduler = scheduler;
        this.applyTopologyUpdate = applyTopologyUpdate;

        for (int i = 0; i < SEEN_SLOTS; i++) {
            seen.set(i, Long.MIN_VALUE);
        }
    }

    @Override
    public void onSlotMigrateCompleted(SlotsMigrated notification) {

        Long seqId = notification.getSeqId();

        if (seqId == null) {
            // malformed, reported by the parser
            return;
        }

        int slot = (int) (seqId & (SEEN_SLOTS - 1));

        if (seen.getAndSet(slot, seqId) == seqId) {
            // copy
            return;
        }

        pendingEvents.offer(notification);

        boolean accepted = scheduler.requestTopologyUpdate(applyPendingMigrations);
        logger.debug("Topology update for SMIGRATED {} {}", seqId, accepted ? "requested" : "not accepted");
    }

    /**
     * Apply all pending events with one topology update, in the order of their sequence ids.
     */
    private CompletionStage<?> applyPendingMigrations() {

        List<SlotsMigrated> events = new ArrayList<>();
        SlotsMigrated event;

        while ((event = pendingEvents.poll()) != null) {
            if (event.getSeqId() > lastProcessedSeqId) {
                events.add(event);
            }
        }

        if (events.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }

        events.sort(Comparator.comparing(SlotsMigrated::getSeqId));
        lastProcessedSeqId = events.get(events.size() - 1).getSeqId();

        return applyTopologyUpdate.apply(events);
    }

}
