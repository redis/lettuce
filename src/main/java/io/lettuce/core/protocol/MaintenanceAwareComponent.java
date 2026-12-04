/*
 * Copyright 2025, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.protocol;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.protocol.MaintenanceNotification.SlotsMigrated;
import io.lettuce.core.protocol.MaintenanceNotification.SlotsMigrating;

import java.net.SocketAddress;
import java.time.Duration;

/**
 * Interface for components that are aware of maintenance events.
 * <p>
 * This interface is part of the internal API and may change without further notice.
 *
 * @author Tihomir Mateev
 * @since 7.0
 * @see ClientOptions#getMaintNotificationsConfig()
 */
public interface MaintenanceAwareComponent {

    /**
     * Called whenever a shard migration is initiated
     */
    default void onMigrateStarted(String shards) {
    }

    /**
     * Called whenever a shard migration is completed
     */
    default void onMigrateCompleted(String shards) {
    }

    /**
     * Called whenever a failover is initiated
     */
    default void onFailoverStarted(String shards) {
    }

    /**
     * Called whenever a failover is completed
     */
    default void onFailoverCompleted(String shards) {
    }

    /**
     * Called whenever a slot migration is initiated.
     *
     * @param notification the {@code SMIGRATING} notification
     * @since 8.0
     */
    default void onSlotMigrateStarted(SlotsMigrating notification) {
    }

    /**
     * Called whenever a slot migration is completed.
     *
     * @param notification the {@code SMIGRATED} notification
     * @since 8.0
     */
    default void onSlotMigrateCompleted(SlotsMigrated notification) {
    }

    /**
     * Called whenever the remote server announces that an endpoint is going to move to another node.
     *
     * @param time time until the endpoint moves
     * @param endpoint address of the target endpoint, {@code null} to re-bind to the current endpoint
     * @since 8.0
     */
    default void onMoving(Duration time, SocketAddress endpoint) {
    }

    /**
     * Called whenever a re-bind has been initiated by the remote server
     * <p>
     * A specific endpoint is going to move to another node within <time> seconds
     * </p>
     * 
     * @param endpoint address of the target endpoint
     * @param time estimated time for the re-bind to complete
     */
    default void onRebindStarted(Duration time, SocketAddress endpoint) {
    }

    /**
     * Called whenever the re-bind has been completed
     */
    default void onRebindCompleted() {
    }

}
