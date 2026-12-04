/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.protocol;

import java.net.SocketAddress;
import java.time.Duration;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisChannelWriter;
import io.lettuce.core.api.push.PushListener;
import io.lettuce.core.api.push.PushMessage;
import io.lettuce.core.protocol.MaintenanceNotification.Moving;
import io.lettuce.core.protocol.MaintenanceNotification.ShardScoped;
import io.lettuce.core.protocol.MaintenanceNotification.SlotsMigrated;
import io.lettuce.core.protocol.MaintenanceNotification.SlotsMigrating;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;

/**
 * Dispatches the maintenance push notifications of one connection to its {@link MaintenanceAwareComponent listeners}.
 * <p>
 * The dispatcher is created with the connection, registered as a push listener of its {@link Endpoint} and lives as long as the
 * connection, so it is in place before the first channel is opened and stays across reconnects. Each notification is decoded
 * once and handed to the listeners on the I/O thread that received it; listeners must not block.
 * <p>
 * The start and the completion of a re-bind are not push notifications; the component performing the re-bind reports them
 * through this dispatcher.
 * <p>
 * This class is part of the internal API and may change without further notice.
 *
 * @since 8.0
 */
public class MaintenanceEventDispatcher implements PushListener {

    private static final InternalLogger logger = InternalLoggerFactory.getInstance(MaintenanceEventDispatcher.class);

    private final CopyOnWriteArrayList<MaintenanceAwareComponent> listeners = new CopyOnWriteArrayList<>();

    /**
     * Create the dispatcher of a connection and register it with the connection's endpoint.
     *
     * @param clientOptions the client options
     * @param pushHandler the endpoint of the connection
     * @return the dispatcher, or {@code null} if maintenance notifications are disabled
     */
    public static MaintenanceEventDispatcher create(ClientOptions clientOptions, PushHandler pushHandler) {

        if (!clientOptions.getMaintNotificationsConfig().maintNotificationsEnabled()) {
            return null;
        }

        MaintenanceEventDispatcher dispatcher = new MaintenanceEventDispatcher();
        pushHandler.addListener(dispatcher);
        return dispatcher;
    }

    /**
     * Add a channel writer as listener if it is a {@link MaintenanceAwareComponent}.
     *
     * @param dispatcher the dispatcher of the connection, may be {@code null}
     * @param writer the writer of the connection
     */
    public static void addListener(MaintenanceEventDispatcher dispatcher, RedisChannelWriter writer) {

        if (dispatcher != null && writer instanceof MaintenanceAwareComponent) {
            dispatcher.addListener((MaintenanceAwareComponent) writer);
        }
    }

    /**
     * Add a listener. Adding the same listener again has no effect.
     *
     * @param listener the listener to add
     */
    public void addListener(MaintenanceAwareComponent listener) {
        listeners.addIfAbsent(listener);
    }

    /**
     * Remove a listener.
     *
     * @param listener the listener to remove
     */
    public void removeListener(MaintenanceAwareComponent listener) {
        listeners.remove(listener);
    }

    @Override
    public void onPushMessage(PushMessage message) {

        MaintenanceNotification notification = MaintenanceNotifications.from(message);
        if (notification == null) {
            return;
        }

        logger.debug("Maintenance notification {} received", notification.getType());

        switch (notification.getType()) {
            case MOVING:
                Moving moving = (Moving) notification;
                notifyListeners(listener -> listener.onMoving(moving.getTime(), moving.getEndpoint()));
                break;
            case MIGRATING:
                String migrating = ((ShardScoped) notification).getShards();
                notifyListeners(listener -> listener.onMigrateStarted(migrating));
                break;
            case MIGRATED:
                String migrated = ((ShardScoped) notification).getShards();
                notifyListeners(listener -> listener.onMigrateCompleted(migrated));
                break;
            case FAILING_OVER:
                String failingOver = ((ShardScoped) notification).getShards();
                notifyListeners(listener -> listener.onFailoverStarted(failingOver));
                break;
            case FAILED_OVER:
                String failedOver = ((ShardScoped) notification).getShards();
                notifyListeners(listener -> listener.onFailoverCompleted(failedOver));
                break;
            case SMIGRATING:
                String slots = ((SlotsMigrating) notification).getSlots().toString();
                notifyListeners(listener -> listener.onSlotMigrateStarted(slots));
                break;
            case SMIGRATED:
                String migrations = ((SlotsMigrated) notification).getMigrations().toString();
                notifyListeners(listener -> listener.onSlotMigrateCompleted(migrations));
                break;
        }
    }

    /**
     * Report that the re-bind announced by a {@code MOVING} notification started.
     */
    void rebindStarted(Duration time, SocketAddress endpoint) {
        notifyListeners(listener -> listener.onRebindStarted(time, endpoint));
    }

    /**
     * Report that the re-bind completed.
     */
    void rebindCompleted() {
        notifyListeners(MaintenanceAwareComponent::onRebindCompleted);
    }

    private void notifyListeners(Consumer<MaintenanceAwareComponent> callback) {

        for (MaintenanceAwareComponent listener : listeners) {
            try {
                callback.accept(listener);
            } catch (RuntimeException e) {
                logger.warn("Maintenance listener {} failed", listener, e);
            }
        }
    }

}
