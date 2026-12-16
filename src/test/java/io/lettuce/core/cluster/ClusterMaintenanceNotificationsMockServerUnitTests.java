/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.cluster;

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

import io.lettuce.core.MaintNotificationsConfig;
import io.lettuce.core.MaintNotificationsConfig.EndpointType;
import io.lettuce.core.RedisCommandTimeoutException;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.RedisURI;
import io.lettuce.core.TimeoutOptions;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import io.lettuce.core.internal.ExceptionFactory;
import io.lettuce.core.protocol.ProtocolVersion;
import io.lettuce.core.resource.ClientResources;
import io.lettuce.core.resource.DefaultClientResources;
import io.lettuce.test.MaintenanceNotificationRecorder;
import io.lettuce.test.resource.FastShutdown;
import io.lettuce.test.server.mock.MockRedisCluster;
import io.lettuce.test.server.mock.ReplyGate;
import io.lettuce.test.server.mock.Resp;
import io.netty.util.HashedWheelTimer;
import io.netty.util.concurrent.DefaultThreadFactory;

/**
 * Tests the handling of slot migration notifications by a real {@link RedisClusterClient} against a {@link MockRedisCluster},
 * which sends the notifications at an exact point of the conversation.
 */
@Tag(UNIT_TEST)
class ClusterMaintenanceNotificationsMockServerUnitTests {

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

    private static final int SOURCE = 0;

    private static final int MIGRATING = 1;

    // the migrating node keeps the rest of its slots, so the commands of this test still go to it afterwards
    private static final int MIGRATED_SLOTS = 100;

    // reply to GET by node
    private static final String[] VALUES = { "from-source", "from-migrating" };

    private MockRedisCluster cluster;

    private HashedWheelTimer timer;

    private ClientResources resources;

    private RedisClusterClient client;

    @BeforeEach
    void setUp() {

        cluster = MockRedisCluster.start(2);
        cluster.node(SOURCE).when("GET").reply(Resp.bulk(VALUES[SOURCE]));
        cluster.node(MIGRATING).when("GET").reply(Resp.bulk(VALUES[MIGRATING]));

        timer = new HashedWheelTimer(new DefaultThreadFactory("test-timer", true), TIMER_TICK.toMillis(),
                TimeUnit.MILLISECONDS);
        resources = DefaultClientResources.builder().timer(timer).build();
        client = RedisClusterClient.create(resources, RedisURI.create("127.0.0.1", cluster.node(SOURCE).getPort()));
    }

    private static ClusterClientOptions options(MaintNotificationsConfig maintNotificationsConfig) {
        return ClusterClientOptions.builder().protocolVersion(ProtocolVersion.RESP3)
                .maintNotificationsConfig(maintNotificationsConfig).timeoutOptions(TimeoutOptions.builder().timeoutCommands()
                        .fixedTimeout(TIMEOUT).relaxedTimeoutsDuringMaintenance(RELAXED_TIMEOUT).build())
                .build();
    }

    @AfterEach
    void tearDown() {
        FastShutdown.shutdown(client);
        FastShutdown.shutdown(resources);
        timer.stop();
        cluster.close();
    }

    @Test
    void shouldSubscribeAndHandleNotificationsOnNodeConnectionsWhenEnabled() throws Exception {

        client.setOptions(options(MaintNotificationsConfig.enabled(EndpointType.EXTERNAL_IP)));

        StatefulRedisClusterConnection<String, String> connection = client.connect();
        MaintenanceNotificationRecorder notifications = MaintenanceNotificationRecorder.listen(connection);
        // open the node connections
        get(connection, SOURCE).get(1, TimeUnit.SECONDS);
        get(connection, MIGRATING).get(1, TimeUnit.SECONDS);

        // the client subscribed on each node; no slot migration yet, so the normal timeout applies
        assertThat(cluster.node(SOURCE).received("CLIENT", "MAINT_NOTIFICATIONS")).isPositive();
        assertThat(cluster.node(MIGRATING).received("CLIENT", "MAINT_NOTIFICATIONS")).isPositive();
        assertGetTimesOut(connection, MIGRATING);

        // slot migration started: timeouts are relaxed
        cluster.node(MIGRATING).push(slotsMigrating());
        notifications.await("SMIGRATING");
        assertThat(slowGet(connection, MIGRATING)).isEqualTo("from-migrating");

        // slot migration completed: the normal timeout applies again after the grace period
        cluster.node(MIGRATING).push(slotsMigrated());
        notifications.await("SMIGRATED");
        Thread.sleep(GRACE_PERIOD.toMillis());
        assertGetTimesOut(connection, MIGRATING);
    }

    private RedisFuture<String> get(StatefulRedisClusterConnection<String, String> connection, int node) {
        return connection.async().get(cluster.keyIn(cluster.firstSlot(node) + MIGRATED_SLOTS, cluster.lastSlot(node)));
    }

    /**
     * Run a {@code GET} on a node whose reply arrives after the command timeout, but within the relaxed timeout.
     */
    private String slowGet(StatefulRedisClusterConnection<String, String> connection, int node) throws Exception {

        cluster.node(node).when("GET").once().delay(SLOW_REPLY).reply(Resp.bulk(VALUES[node]));
        return get(connection, node).get(2, TimeUnit.SECONDS);
    }

    /**
     * Run a {@code GET} on a node that holds the reply back and expect the normal timeout, not the relaxed one, to expire it.
     */
    private void assertGetTimesOut(StatefulRedisClusterConnection<String, String> connection, int node) {

        ReplyGate timedOut = new ReplyGate();
        cluster.node(node).when("GET").once().waitFor(timedOut).reply(Resp.bulk(VALUES[node]));

        assertThatThrownBy(() -> get(connection, node).get(2, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
                .satisfies(failure -> assertThat(failure.getCause()).isInstanceOf(RedisCommandTimeoutException.class)
                        .hasMessageEndingWith(NORMAL_TIMEOUT_EXPIRED));
        timedOut.open();
    }

    private String slotsMigrating() {
        return Resp.push("SMIGRATING", 1, migratedSlots());
    }

    private String migratedSlots() {
        return cluster.firstSlot(MIGRATING) + "-" + (cluster.firstSlot(MIGRATING) + MIGRATED_SLOTS - 1);
    }

    private String slotsMigrated() {

        String migration = Resp.array(Resp.bulk(cluster.node(MIGRATING).getAddress()),
                Resp.bulk(cluster.node(SOURCE).getAddress()), Resp.bulk(migratedSlots()));

        return ">3\r\n" + Resp.bulk("SMIGRATED") + Resp.integer(2) + Resp.array(migration);
    }

}
