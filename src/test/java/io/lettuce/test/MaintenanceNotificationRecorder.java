/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.push.PushListener;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;

/**
 * Records the maintenance notifications a connection receives, so a test can wait until the client handled one.
 * <p>
 * Push listeners run in registration order. The client registers its own handling when the connection is created, so it is done
 * by the time this listener, added afterwards, sees the message.
 */
public class MaintenanceNotificationRecorder {

    private final List<String> received = new CopyOnWriteArrayList<>();

    private MaintenanceNotificationRecorder() {
    }

    /**
     * Start recording on a standalone connection.
     */
    public static MaintenanceNotificationRecorder listen(StatefulRedisConnection<?, ?> connection) {

        MaintenanceNotificationRecorder recorder = new MaintenanceNotificationRecorder();
        PushListener listener = message -> recorder.received.add(message.getType());
        connection.addListener(listener);
        return recorder;
    }

    /**
     * Start recording on the node connections of a cluster connection.
     */
    public static MaintenanceNotificationRecorder listen(StatefulRedisClusterConnection<?, ?> connection) {

        MaintenanceNotificationRecorder recorder = new MaintenanceNotificationRecorder();
        connection.addListener((node, message) -> recorder.received.add(message.getType()));
        return recorder;
    }

    /**
     * Wait until a notification of the given type, e.g. {@code MIGRATING}, was received and consume it, so the next call waits
     * for a new one. Fails after the default wait timeout.
     */
    public void await(String type) {
        Wait.untilTrue(() -> received.remove(type)).message("No " + type + " notification received").waitOrTimeout();
    }

}
