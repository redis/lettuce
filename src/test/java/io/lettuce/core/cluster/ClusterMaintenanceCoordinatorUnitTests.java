/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.cluster;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.protocol.MaintenanceNotification.SlotsMigrated;
import io.lettuce.core.protocol.SlotMigrationNotifications;

/**
 * Unit tests for {@link ClusterMaintenanceCoordinator}.
 */
@Tag(UNIT_TEST)
class ClusterMaintenanceCoordinatorUnitTests {

    private final AtomicBoolean accept = new AtomicBoolean(true);

    private final List<Supplier<CompletionStage<?>>> requested = new CopyOnWriteArrayList<>();

    private final List<List<SlotsMigrated>> applied = new CopyOnWriteArrayList<>();

    private final ClusterTopologyRefreshScheduler scheduler = mock(ClusterTopologyRefreshScheduler.class);

    private final ClusterMaintenanceCoordinator sut = new ClusterMaintenanceCoordinator(scheduler, events -> {
        applied.add(events);
        return CompletableFuture.completedFuture(null);
    });

    @BeforeEach
    void setUp() {

        when(scheduler.requestTopologyUpdate(any())).thenAnswer(invocation -> {
            requested.add(invocation.getArgument(0));
            return accept.get();
        });
    }

    @Test
    void shouldApplyTheMigrationsOfTheNotification() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(7, "10.0.0.1:6379", "10.0.0.9:6379", "0-9"));

        assertThat(requested).hasSize(1);

        requested.get(0).get();

        assertThat(applied).hasSize(1);
        assertThat(applied.get(0)).hasSize(1);
        assertThat(applied.get(0).get(0).getMigrations().get(0).getDestination().getHostText()).isEqualTo("10.0.0.9");
    }

    @Test
    void shouldRequestUpdateForNotificationWithoutMigrations() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));
        requested.get(0).get();

        assertThat(applied).hasSize(1);
        assertThat(applied.get(0).get(0).getMigrations()).isEmpty();
    }

    @Test
    void shouldRequestUpdateOncePerSeqId() {

        for (int i = 0; i < 5; i++) {
            sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));
        }

        assertThat(requested).hasSize(1);
    }

    @Test
    void shouldRequestTheSameUpdateForEachNewerSeqId() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(2));
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(2));

        assertThat(requested).hasSize(2);
        assertThat(requested.get(0)).isSameAs(requested.get(1));
    }

    @Test
    void shouldApplyAllPendingEventsWithOneUpdate() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1, "10.0.0.1:6379", "10.0.0.2:6379", "0-9"));
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(2, "10.0.0.1:6379", "10.0.0.3:6379", "10-19"));

        requested.get(0).get();
        requested.get(1).get();

        assertThat(applied).hasSize(1);
        assertThat(applied.get(0)).extracting(SlotsMigrated::getSeqId).containsExactly(1L, 2L);
    }

    @Test
    void shouldApplyEventReceivedAfterAnUpdate() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));
        requested.get(0).get();

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(2));
        requested.get(1).get();

        assertThat(applied).hasSize(2);
    }

    @Test
    void shouldPassPendingEventsInSeqIdOrderToOneUpdate() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(6, "10.0.0.1:6379", "10.0.0.6:6379", "0-9"));
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(5, "10.0.0.1:6379", "10.0.0.5:6379", "10-19"));

        assertThat(requested).hasSize(2);

        requested.get(0).get();
        requested.get(1).get();

        assertThat(applied).hasSize(1);
        assertThat(applied.get(0)).extracting(SlotsMigrated::getSeqId).containsExactly(5L, 6L);
    }

    @Test
    void shouldIgnoreOlderSeqIdReceivedAfterNewerWasProcessed() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(6));
        requested.get(0).get();

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(5));
        requested.get(1).get();

        assertThat(applied).hasSize(1);
    }

    @Test
    void shouldIgnoreCopyOfProcessedSeqIdNoLongerRemembered() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));
        requested.get(0).get();

        // shares the slot of sequence id 1
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(65));
        requested.get(1).get();

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));
        requested.get(2).get();

        assertThat(applied).hasSize(2);
    }

    @Test
    void shouldIgnoreNotificationWithoutSeqId() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigratedWithoutSeqId());

        assertThat(requested).isEmpty();
    }

    @Test
    void shouldNotRetryWhenUpdateWasNotAccepted() {

        accept.set(false);
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));

        accept.set(true);
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));

        assertThat(requested).hasSize(1);
    }

    @Test
    void shouldRequestUpdateOnceForConcurrentCopies() throws InterruptedException {

        int threads = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        SlotsMigrated notification = SlotMigrationNotifications.smigrated(1);

        try {
            for (int i = 0; i < threads; i++) {
                executor.execute(() -> {
                    try {
                        start.await();
                        sut.onSlotMigrateCompleted(notification);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }

            start.countDown();
            assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
        } finally {
            executor.shutdownNow();
        }

        assertThat(requested).hasSize(1);
    }

}
