/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.cluster;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.MaintNotificationsConfig;
import io.lettuce.core.MaintNotificationsConfig.EndpointType;
import io.lettuce.core.RedisURI;
import io.lettuce.core.cluster.ClusterTopologyRefreshOptions.RefreshTrigger;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import io.lettuce.core.protocol.ProtocolVersion;
import io.lettuce.test.MaintenanceNotificationRecorder;
import io.lettuce.test.Wait;
import io.lettuce.test.resource.FastShutdown;
import io.lettuce.test.server.mock.MockRedisCluster;
import io.lettuce.test.server.mock.ReplyGate;
import io.lettuce.test.server.mock.Resp;

/**
 * Tests the topology update a real {@link RedisClusterClient} runs on {@code SMIGRATED} against a {@link MockRedisCluster}.
 * Periodic refresh is off and adaptive refresh is on only where a test says so, so every other refresh counted here was caused
 * by a notification.
 */
@Tag(UNIT_TEST)
class ClusterTopologyUpdateMockServerUnitTests {

    private static final int TARGET = 0;

    private static final int SOURCE = 1;

    // long enough for a refresh to start, if one was requested
    private static final Duration QUIET_PERIOD = Duration.ofMillis(200);

    private MockRedisCluster cluster;

    private RedisClusterClient client;

    private StatefulRedisClusterConnection<String, String> connection;

    // two slot ranges of the source, migrated one after the other
    private int firstSlot;

    private int lastSlot;

    private int nextFirstSlot;

    private int nextLastSlot;

    @BeforeEach
    void setUp() {

        cluster = MockRedisCluster.start(2);
        cluster.node(TARGET).when("GET").reply(Resp.bulk("from-target"));
        cluster.node(SOURCE).when("GET").reply(Resp.bulk("from-source"));

        firstSlot = cluster.firstSlot(SOURCE);
        lastSlot = firstSlot + 499;
        nextFirstSlot = lastSlot + 1;
        nextLastSlot = nextFirstSlot + 499;

        client = RedisClusterClient.create(RedisURI.create("127.0.0.1", cluster.node(TARGET).getPort()));
    }

    @AfterEach
    void tearDown() {
        FastShutdown.shutdown(client);
        cluster.close();
    }

    @Test
    void shouldMoveSlotsWithoutRefreshOnSlotMigration() throws Exception {

        connect(MaintNotificationsConfig.enabled(EndpointType.EXTERNAL_IP));
        String key = cluster.keyIn(firstSlot, lastSlot);
        assertThat(get(key)).isEqualTo("from-source");
        long refreshes = refreshes();

        // a migration between two nodes the client knows, reported by both
        migrateSlots(1L, firstSlot, lastSlot);

        Wait.untilEquals(TARGET, () -> nodeServing(firstSlot)).waitOrTimeout();
        assertThat(get(key)).isEqualTo("from-target");
        assertThat(nodeServing(nextFirstSlot)).isEqualTo(SOURCE);

        // the next migration
        migrateSlots(2L, nextFirstSlot, nextLastSlot);

        Wait.untilEquals(TARGET, () -> nodeServing(nextFirstSlot)).waitOrTimeout();

        // a late copy of the first migration and a notification without a sequence id
        cluster.node(SOURCE).push(slotsMigrated(1L, firstSlot, lastSlot));
        cluster.node(SOURCE).push(slotsMigrated(null, nextFirstSlot, nextLastSlot));

        Thread.sleep(QUIET_PERIOD.toMillis());
        assertThat(refreshes()).isEqualTo(refreshes);
    }

    /**
     * A {@code SMIGRATED} that arrives while a topology refresh is still running is not dropped: its slots are moved after the
     * running refresh, which would otherwise overwrite the move with the topology it loaded.
     */
    @Test
    void shouldMoveSlotsAfterRunningRefresh() throws Exception {

        connect(MaintNotificationsConfig.enabled(EndpointType.EXTERNAL_IP), RefreshTrigger.MOVED_REDIRECT);
        MaintenanceNotificationRecorder notifications = MaintenanceNotificationRecorder.listen(connection);
        String key = cluster.keyIn(firstSlot, lastSlot);
        long refreshes = refreshes();

        // slots moved without a notification: the redirect starts an adaptive refresh, which the source keeps waiting
        ReplyGate refreshGate = new ReplyGate();
        cluster.node(SOURCE).when("CLUSTER").once().waitFor(refreshGate).reply(() -> cluster.clusterNodes(SOURCE));
        cluster.moveSlots(firstSlot, lastSlot, SOURCE, TARGET);
        cluster.node(SOURCE).when("GET").once().reply(moved(key, TARGET));
        assertThat(get(key)).isEqualTo("from-target");
        Wait.untilEquals(refreshes + 1, this::refreshes).waitOrTimeout();

        // a migration completes meanwhile; the nodes still report its slots on the source
        cluster.node(SOURCE).push(slotsMigrated(1L, nextFirstSlot, nextLastSlot));
        notifications.await("SMIGRATED");
        Thread.sleep(QUIET_PERIOD.toMillis());
        assertThat(nodeServing(nextFirstSlot)).isEqualTo(SOURCE);

        refreshGate.open();

        Wait.untilEquals(TARGET, () -> nodeServing(nextFirstSlot)).waitOrTimeout();
        assertThat(nodeServing(firstSlot)).isEqualTo(TARGET);
        assertThat(refreshes()).isEqualTo(refreshes + 1);
    }

    /**
     * Slots that moved to a node the client does not know cannot be moved in place: the topology is loaded from that node only.
     */
    @Test
    void shouldLoadTopologyFromUnknownDestination() throws Exception {

        connect(MaintNotificationsConfig.enabled(EndpointType.EXTERNAL_IP));
        String key = cluster.keyIn(firstSlot, lastSlot);
        long refreshes = refreshes();

        int added = cluster.addNode();
        cluster.node(added).when("GET").reply(Resp.bulk("from-added"));
        cluster.moveSlots(firstSlot, lastSlot, SOURCE, added);
        cluster.node(SOURCE).push(slotsMigrated(1L, firstSlot, lastSlot, added));

        Wait.untilEquals(cluster.node(added).getPort(), () -> portServing(firstSlot)).waitOrTimeout();
        assertThat(get(key)).isEqualTo("from-added");
        assertThat(cluster.node(added).received("CLUSTER")).isEqualTo(1);
        assertThat(refreshes()).isEqualTo(refreshes);
        assertThat(cluster.node(TARGET).received("CLUSTER")).isEqualTo(1);
    }

    @Test
    void shouldNotSubscribeToNotificationsWhenDisabled() throws Exception {

        connect(MaintNotificationsConfig.disabled());

        // without the subscription a server sends no notifications, so nothing can trigger a refresh
        assertThat(cluster.node(SOURCE).received("CLIENT", "MAINT_NOTIFICATIONS")).isZero();
        assertThat(cluster.node(TARGET).received("CLIENT", "MAINT_NOTIFICATIONS")).isZero();
    }

    /**
     * Connect and open the connections to both nodes.
     */
    private void connect(MaintNotificationsConfig maintNotificationsConfig, RefreshTrigger... adaptiveTriggers)
            throws Exception {

        ClusterTopologyRefreshOptions.Builder refreshOptions = ClusterTopologyRefreshOptions.builder();
        if (adaptiveTriggers.length > 0) {
            refreshOptions.enableAdaptiveRefreshTrigger(adaptiveTriggers);
        }

        client.setOptions(ClusterClientOptions.builder().protocolVersion(ProtocolVersion.RESP3)
                .maintNotificationsConfig(maintNotificationsConfig).topologyRefreshOptions(refreshOptions.build()).build());

        connection = client.connect();
        get(cluster.keyFor(TARGET));
        get(cluster.keyFor(SOURCE));
    }

    private String get(String key) throws Exception {
        return connection.async().get(key).get(1, TimeUnit.SECONDS);
    }

    /**
     * @return how often the client loaded the topology from the source, which a refresh does once.
     */
    private long refreshes() {
        return cluster.node(SOURCE).received("CLUSTER");
    }

    /**
     * @return the index of the node that serves the slot according to the client.
     */
    private int nodeServing(int slot) {
        return portServing(slot) == cluster.node(TARGET).getPort() ? TARGET : SOURCE;
    }

    /**
     * @return the port of the node that serves the slot according to the client.
     */
    private int portServing(int slot) {
        return client.getPartitions().getPartitionBySlot(slot).getUri().getPort();
    }

    /**
     * @return the redirect of a node that no longer serves the slot of the key.
     */
    private String moved(String key, int to) {
        return "-MOVED " + SlotHash.getSlot(key) + " " + cluster.node(to).getAddress() + "\r\n";
    }

    /**
     * Move the slots from the source to the target and let both nodes send the {@code SMIGRATED} for it.
     */
    private void migrateSlots(long seqId, int firstSlot, int lastSlot) {

        cluster.moveSlots(firstSlot, lastSlot, SOURCE, TARGET);
        cluster.node(SOURCE).push(slotsMigrated(seqId, firstSlot, lastSlot));
        cluster.node(TARGET).push(slotsMigrated(seqId, firstSlot, lastSlot));
    }

    /**
     * @return the {@code SMIGRATED} for slots that moved from the source to the target.
     */
    private String slotsMigrated(Long seqId, int firstSlot, int lastSlot) {
        return slotsMigrated(seqId, firstSlot, lastSlot, TARGET);
    }

    /**
     * @return the {@code SMIGRATED} for slots that moved from the source to the given node.
     */
    private String slotsMigrated(Long seqId, int firstSlot, int lastSlot, int to) {

        String migrations = Resp.array(Resp.array(Resp.bulk(cluster.node(SOURCE).getAddress()),
                Resp.bulk(cluster.node(to).getAddress()), Resp.bulk(firstSlot + "-" + lastSlot)));

        if (seqId == null) {
            return ">2\r\n" + Resp.bulk("SMIGRATED") + migrations;
        }
        return ">3\r\n" + Resp.bulk("SMIGRATED") + Resp.integer(seqId) + migrations;
    }

}
