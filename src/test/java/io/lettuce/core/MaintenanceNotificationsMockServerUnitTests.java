/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.MaintNotificationsConfig.EndpointType;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.internal.ExceptionFactory;
import io.lettuce.core.protocol.ProtocolVersion;
import io.lettuce.core.resource.ClientResources;
import io.lettuce.core.resource.DefaultClientResources;
import io.lettuce.test.MaintenanceNotificationRecorder;
import io.lettuce.test.resource.FastShutdown;
import io.lettuce.test.server.mock.MockRedisServer;
import io.lettuce.test.server.mock.ReplyGate;
import io.lettuce.test.server.mock.Resp;
import io.netty.util.HashedWheelTimer;
import io.netty.util.concurrent.DefaultThreadFactory;

/**
 * Tests the handling of maintenance notifications by a real {@link RedisClient} against a {@link MockRedisServer}, which sends
 * the notifications at an exact point of the conversation.
 */
@Tag(UNIT_TEST)
class MaintenanceNotificationsMockServerUnitTests {

    // expires a command whose reply is slow, unless timeouts are relaxed
    private static final Duration TIMEOUT = Duration.ofMillis(50);

    private static final Duration RELAXED_TIMEOUT = Duration.ofMillis(300);

    // longer than TIMEOUT, shorter than TIMEOUT + RELAXED_TIMEOUT
    private static final Duration SLOW_REPLY = Duration.ofMillis(200);

    // timeouts stay relaxed this long after the maintenance completed
    private static final Duration GRACE_PERIOD = RELAXED_TIMEOUT;

    // end of the failure message when the normal, not the relaxed, timeout expired the command
    private static final String NORMAL_TIMEOUT_EXPIRED = ExceptionFactory.createTimeoutException(TIMEOUT).getMessage();

    // the default timer ticks every 100 ms, too coarse for the timeouts above
    private static final Duration TIMER_TICK = Duration.ofMillis(10);

    private static final String MIGRATING = Resp.push("MIGRATING", 1, 15, "1");

    private static final String MIGRATED = Resp.push("MIGRATED", 2, "1");

    private MockRedisServer server;

    private HashedWheelTimer timer;

    private ClientResources resources;

    private RedisClient client;

    @BeforeEach
    void setUp() {

        server = MockRedisServer.start();
        server.when("GET").reply(Resp.bulk("from-server"));

        timer = new HashedWheelTimer(new DefaultThreadFactory("test-timer", true), TIMER_TICK.toMillis(),
                TimeUnit.MILLISECONDS);
        resources = DefaultClientResources.builder().timer(timer).build();
        client = RedisClient.create(resources, RedisURI.create("127.0.0.1", server.getPort()));
    }

    private static ClientOptions options(MaintNotificationsConfig maintNotificationsConfig) {
        return ClientOptions.builder().protocolVersion(ProtocolVersion.RESP3).maintNotificationsConfig(maintNotificationsConfig)
                .timeoutOptions(TimeoutOptions.builder().timeoutCommands().fixedTimeout(TIMEOUT)
                        .relaxedTimeoutsDuringMaintenance(RELAXED_TIMEOUT).build())
                .build();
    }

    @AfterEach
    void tearDown() {
        FastShutdown.shutdown(client);
        FastShutdown.shutdown(resources);
        timer.stop();
        server.close();
    }

    @Test
    void shouldSubscribeAndHandleNotificationsWhenEnabled() throws Exception {

        client.setOptions(options(MaintNotificationsConfig.enabled(EndpointType.EXTERNAL_IP)));

        StatefulRedisConnection<String, String> connection = client.connect();
        MaintenanceNotificationRecorder notifications = MaintenanceNotificationRecorder.listen(connection);

        // the client subscribed during the handshake; no maintenance yet, so the normal timeout applies
        assertThat(server.received("CLIENT", "MAINT_NOTIFICATIONS")).isEqualTo(1);
        assertGetTimesOut(connection);

        // maintenance started: timeouts are relaxed
        server.push(MIGRATING);
        notifications.await("MIGRATING");
        assertThat(slowGet(connection)).isEqualTo("from-server");

        // maintenance completed: the normal timeout applies again after the grace period
        server.push(MIGRATED);
        notifications.await("MIGRATED");
        Thread.sleep(GRACE_PERIOD.toMillis());
        assertGetTimesOut(connection);
    }

    /**
     * Run a {@code GET} whose reply arrives after the command timeout, but within the relaxed timeout.
     */
    private String slowGet(StatefulRedisConnection<String, String> connection) throws Exception {

        server.when("GET").once().delay(SLOW_REPLY).reply(Resp.bulk("from-server"));
        return connection.async().get("key").get(2, TimeUnit.SECONDS);
    }

    /**
     * Run a {@code GET} whose reply the server holds back and expect the normal timeout, not the relaxed one, to expire it.
     */
    private void assertGetTimesOut(StatefulRedisConnection<String, String> connection) {

        ReplyGate timedOut = new ReplyGate();
        server.when("GET").once().waitFor(timedOut).reply(Resp.bulk("from-server"));

        assertThatThrownBy(() -> connection.async().get("key").get(2, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
                .satisfies(failure -> assertThat(failure.getCause()).isInstanceOf(RedisCommandTimeoutException.class)
                        .hasMessageEndingWith(NORMAL_TIMEOUT_EXPIRED));
        timedOut.open();
    }

}
