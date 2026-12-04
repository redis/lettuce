/*
 * Copyright 2025, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.protocol;

import io.lettuce.core.ClientOptions;

import java.net.SocketAddress;
import java.time.Duration;

/**
 * Interface for components that are aware of maintenance events.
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
     * @param slots the migrating slots
     * @since 8.0
     */
    default void onSlotMigrateStarted(String slots) {
    }

    /**
     * Called whenever a slot migration is completed.
     *
     * @param migrations the completed migrations, each with source, destination and slots
     * @since 8.0
     */
    default void onSlotMigrateCompleted(String migrations) {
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
