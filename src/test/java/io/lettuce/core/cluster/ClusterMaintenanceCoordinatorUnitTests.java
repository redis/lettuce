/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.cluster;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.protocol.MaintenanceNotification.SlotMigration;
import io.lettuce.core.protocol.MaintenanceNotification.SlotsMigrated;
import io.lettuce.core.protocol.SlotMigrationNotifications;

/**
 * Unit tests for {@link ClusterMaintenanceCoordinator}.
 */
@Tag(UNIT_TEST)
class ClusterMaintenanceCoordinatorUnitTests {

    private final AtomicInteger updateRequests = new AtomicInteger();

    private final AtomicBoolean accept = new AtomicBoolean(true);

    private final List<Long> requestedSeqIds = new CopyOnWriteArrayList<>();

    private final List<List<SlotMigration>> requested = new CopyOnWriteArrayList<>();

    private final ClusterTopologyRefreshScheduler scheduler = mock(ClusterTopologyRefreshScheduler.class);

    private final ClusterMaintenanceCoordinator sut = new ClusterMaintenanceCoordinator(scheduler);

    @BeforeEach
    void setUp() {

        when(scheduler.requestTopologyUpdate(anyLong(), anyList())).thenAnswer(invocation -> {
            updateRequests.incrementAndGet();
            requestedSeqIds.add(invocation.getArgument(0));
            requested.add(invocation.getArgument(1));
            return accept.get();
        });
    }

    @Test
    void shouldRequestUpdateWithTheMigrationsOfTheNotification() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(7, "10.0.0.1:6379", "10.0.0.9:6379", "0-9"));

        assertThat(updateRequests).hasValue(1);
        assertThat(requestedSeqIds).containsExactly(7L);
        assertThat(requested.get(0)).hasSize(1);
        assertThat(requested.get(0).get(0).getDestination().getHostText()).isEqualTo("10.0.0.9");
    }

    @Test
    void shouldRequestUpdateWithoutMigrationsForNotificationWithoutPayload() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));

        assertThat(updateRequests).hasValue(1);
        assertThat(requested.get(0)).isEmpty();
    }

    @Test
    void shouldRequestUpdateOncePerSeqId() {

        for (int i = 0; i < 5; i++) {
            sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));
        }

        assertThat(updateRequests).hasValue(1);
    }

    @Test
    void shouldRequestUpdateForEachNewerSeqId() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(2));
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(2));

        assertThat(updateRequests).hasValue(2);
    }

    @Test
    void shouldIgnoreOlderSeqId() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(6));
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(5));

        assertThat(updateRequests).hasValue(1);
    }

    @Test
    void shouldIgnoreNotificationWithoutSeqId() {

        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigratedWithoutSeqId());

        assertThat(updateRequests).hasValue(0);
    }

    @Test
    void shouldNotRetryWhenUpdateWasNotAccepted() {

        accept.set(false);
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));

        accept.set(true);
        sut.onSlotMigrateCompleted(SlotMigrationNotifications.smigrated(1));

        assertThat(updateRequests).hasValue(1);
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

        assertThat(updateRequests).hasValue(1);
    }

}
