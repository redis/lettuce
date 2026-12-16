package io.lettuce.core.cluster;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static io.lettuce.core.protocol.SlotMigrationNotifications.smigrated;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.net.SocketAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.RedisConnectionException;
import io.lettuce.core.RedisException;
import io.lettuce.core.RedisURI;
import io.lettuce.core.cluster.models.partitions.Partitions;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;
import io.lettuce.core.cluster.topology.ClusterTopologyRefresh;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.internal.Futures;
import io.lettuce.core.protocol.MaintenanceNotification.SlotsMigrated;
import io.lettuce.test.resource.FastShutdown;
import io.lettuce.test.resource.TestClientResources;

/**
 * Unit tests for {@link RedisClusterClient}.
 */
@Tag(UNIT_TEST)
class RedisClusterClientUnitTests {

    @Test
    void connectAsyncShouldNotWrapConnectFailureInCompletionException() {

        RedisConnectionException lookupFailure = new RedisConnectionException("Cannot resolve node address");
        RedisClusterClient clusterClient = clientFailingSocketAddressLookup(lookupFailure);

        try {
            CompletableFuture<?> future = clusterClient.connectAsync(StringCodec.UTF8);

            assertConnectFailure(future, lookupFailure);
        } finally {
            FastShutdown.shutdown(clusterClient);
        }
    }

    @Test
    void connectPubSubAsyncShouldNotWrapConnectFailureInCompletionException() {

        RedisConnectionException lookupFailure = new RedisConnectionException("Cannot resolve node address");
        RedisClusterClient clusterClient = clientFailingSocketAddressLookup(lookupFailure);

        try {
            CompletableFuture<?> future = clusterClient.connectPubSubAsync(StringCodec.UTF8);

            assertConnectFailure(future, lookupFailure);
        } finally {
            FastShutdown.shutdown(clusterClient);
        }
    }

    private static RedisClusterClient clientFailingSocketAddressLookup(RedisConnectionException lookupFailure) {

        RedisClusterClient clusterClient = new RedisClusterClient(TestClientResources.get(),
                Collections.singletonList(RedisURI.create("redis://foo"))) {

            @Override
            protected Supplier<CompletionStage<SocketAddress>> getSocketAddressSupplier(Supplier<Partitions> partitionsSupplier,
                    Function<Partitions, Collection<RedisClusterNode>> sortFunction) {
                return () -> Futures.failed(lookupFailure);
            }

        };
        clusterClient.setPartitions(new Partitions());
        return clusterClient;
    }

    @Test
    void topologyUpdateShouldMoveMigratedSlotsToKnownDestination() {

        CountingClusterClient clusterClient = clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199);

        try {
            CompletionStage<Void> update = clusterClient
                    .applyTopologyUpdate(events(smigrated(1, "10.0.0.1:6379", "10.0.0.2:6379", "10-19,50")));

            Partitions partitions = clusterClient.getPartitions();
            assertThat(update.toCompletableFuture()).isCompleted();
            assertThat(partitions.getMasterBySlot(9).getUri().getHost()).isEqualTo("10.0.0.1");
            assertThat(partitions.getMasterBySlot(10).getUri().getHost()).isEqualTo("10.0.0.2");
            assertThat(partitions.getPartitionBySlot(19).getUri().getHost()).isEqualTo("10.0.0.2");
            assertThat(partitions.getMasterBySlot(50).getUri().getHost()).isEqualTo("10.0.0.2");
            assertThat(partitions.getMasterBySlot(20).getUri().getHost()).isEqualTo("10.0.0.1");
            assertThat(partitions.getPartition("10.0.0.1", 6379).getSlots()).hasSize(89);
            assertThat(partitions.getPartition("10.0.0.2", 6379).getSlots()).hasSize(111);
            assertThat(clusterClient.topologyLoads).isEmpty();
            assertThat(clusterClient.connectionUpdates).hasValue(1);
        } finally {
            FastShutdown.shutdown(clusterClient);
        }
    }

    @Test
    void topologyUpdateShouldKeepSourceWithoutSlotsInTopology() {

        CountingClusterClient clusterClient = clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199);

        try {
            clusterClient.applyTopologyUpdate(events(smigrated(1, "10.0.0.1:6379", "10.0.0.2:6379", "0-99")));

            Partitions partitions = clusterClient.getPartitions();
            assertThat(partitions).hasSize(2);
            assertThat(partitions.getPartition("10.0.0.1", 6379).hasNoSlots()).isTrue();
            assertThat(partitions.getMasterBySlot(0).getUri().getHost()).isEqualTo("10.0.0.2");
        } finally {
            FastShutdown.shutdown(clusterClient);
        }
    }

    @Test
    void topologyUpdateShouldMoveSlotsToDestinationKnownByAlias() {

        CountingClusterClient clusterClient = clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199);
        clusterClient.getPartitions().getPartition("10.0.0.2", 6379).addAlias(RedisURI.create("node-2.example", 6379));

        try {
            clusterClient.applyTopologyUpdate(events(smigrated(1, "10.0.0.1:6379", "node-2.example:6379", "10-19")));

            assertThat(clusterClient.getPartitions().getMasterBySlot(10).getUri().getHost()).isEqualTo("10.0.0.2");
            assertThat(clusterClient.topologyLoads).isEmpty();
        } finally {
            FastShutdown.shutdown(clusterClient);
        }
    }

    @Test
    void topologyUpdateShouldNotChangeTopologyThatAlreadyHasTheMigration() {

        CountingClusterClient clusterClient = clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199);

        try {
            CompletionStage<Void> update = clusterClient
                    .applyTopologyUpdate(events(smigrated(1, "10.0.0.1:6379", "10.0.0.2:6379", "100-109")));

            assertThat(update.toCompletableFuture()).isCompleted();
            assertThat(clusterClient.getPartitions().getPartition("10.0.0.2", 6379).getSlots()).hasSize(100);
            assertThat(clusterClient.topologyLoads).isEmpty();
            assertThat(clusterClient.connectionUpdates).hasValue(0);
        } finally {
            FastShutdown.shutdown(clusterClient);
        }
    }

    @Test
    void topologyUpdateShouldMoveSlotsOfAllEventsAtOnce() {

        CountingClusterClient clusterClient = clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199);

        try {
            clusterClient.applyTopologyUpdate(events(smigrated(1, "10.0.0.1:6379", "10.0.0.2:6379", "10-19"),
                    smigrated(2, "10.0.0.1:6379", "10.0.0.2:6379", "20-29")));

            Partitions partitions = clusterClient.getPartitions();
            assertThat(partitions.getMasterBySlot(10).getUri().getHost()).isEqualTo("10.0.0.2");
            assertThat(partitions.getMasterBySlot(20).getUri().getHost()).isEqualTo("10.0.0.2");
            assertThat(clusterClient.topologyLoads).isEmpty();
            assertThat(clusterClient.connectionUpdates).hasValue(1);
        } finally {
            FastShutdown.shutdown(clusterClient);
        }
    }

    @Test
    void topologyUpdateShouldMoveSlotsInTheOrderOfTheEvents() {

        CountingClusterClient clusterClient = clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199, "10.0.0.3", 200, 299);

        try {
            // the second event moves on the slots the first one delivered
            clusterClient.applyTopologyUpdate(events(smigrated(1, "10.0.0.1:6379", "10.0.0.2:6379", "10-19"),
                    smigrated(2, "10.0.0.2:6379", "10.0.0.3:6379", "10-14")));

            Partitions partitions = clusterClient.getPartitions();
            assertThat(partitions.getMasterBySlot(10).getUri().getHost()).isEqualTo("10.0.0.3");
            assertThat(partitions.getMasterBySlot(15).getUri().getHost()).isEqualTo("10.0.0.2");
            assertThat(clusterClient.topologyLoads).isEmpty();
        } finally {
            FastShutdown.shutdown(clusterClient);
        }
    }

    @Test
    void topologyUpdateShouldRefreshForUnknownDestination() {

        assertRefreshedWithoutMove(clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199),
                smigrated(1, "10.0.0.1:6379", "10.0.0.9:6379", "10-19"));
    }

    @Test
    void topologyUpdateShouldRefreshForReplicaDestination() {

        CountingClusterClient clusterClient = clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199);
        Partitions partitions = clusterClient.getPartitions();
        partitions.add(new RedisClusterNode(RedisURI.create("10.0.0.3", 6379), "replica", true, "node-0", 0, 0, 0,
                Collections.emptyList(), Collections.singleton(RedisClusterNode.NodeFlag.REPLICA)));
        partitions.updateCache();

        assertRefreshedWithoutMove(clusterClient, smigrated(1, "10.0.0.1:6379", "10.0.0.3:6379", "10-19"));
    }

    @Test
    void topologyUpdateShouldRefreshForSlotsOwnedByThirdNode() {

        assertRefreshedWithoutMove(clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199, "10.0.0.3", 200, 299),
                smigrated(1, "10.0.0.3:6379", "10.0.0.2:6379", "10-19"));
    }

    @Test
    void topologyUpdateShouldNotMoveAnySlotsIfOneMigrationCannotBeMoved() {

        assertRefreshedWithoutMove(clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199),
                smigrated(1, "10.0.0.1:6379", "10.0.0.2:6379", "10-19", "10.0.0.1:6379", "10.0.0.9:6379", "20-29"));
    }

    @Test
    void topologyUpdateShouldNotMoveAnySlotsIfOneEventCannotBeMoved() {

        assertRefreshedWithoutMove(clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199),
                smigrated(1, "10.0.0.1:6379", "10.0.0.2:6379", "10-19"),
                smigrated(2, "10.0.0.1:6379", "10.0.0.9:6379", "20-29"));
    }

    @Test
    void topologyUpdateShouldRefreshForEventWithoutMigrations() {

        assertRefreshedWithoutMove(clientWithMasters("10.0.0.1", 0, 99, "10.0.0.2", 100, 199),
                smigrated(1, "10.0.0.1:6379", "10.0.0.2:6379", "10-19"), smigrated(2));
    }

    /**
     * Assert that the update leaves the slots where they are and loads the topology from the regular refresh sources.
     */
    private static void assertRefreshedWithoutMove(CountingClusterClient clusterClient, SlotsMigrated... events) {

        try {
            clusterClient.applyTopologyUpdate(events(events));

            assertThat(clusterClient.getPartitions().getMasterBySlot(10).getUri().getHost()).isEqualTo("10.0.0.1");
            assertThat(clusterClient.connectionUpdates).hasValue(0);
            assertThat(clusterClient.topologyLoads).isNotEmpty();
            TopologyLoad load = clusterClient.topologyLoads.get(0);
            assertThat(load.discovery).isTrue();
            assertThat(load.seeds).extracting(RedisURI::getHost).contains("10.0.0.1", "10.0.0.2");
        } finally {
            FastShutdown.shutdown(clusterClient);
        }
    }

    private static List<SlotsMigrated> events(SlotsMigrated... events) {
        return Arrays.asList(events);
    }

    /**
     * @param masters {@code host, firstSlot, lastSlot} of each master
     */
    private static CountingClusterClient clientWithMasters(Object... masters) {

        CountingClusterClient clusterClient = new CountingClusterClient();
        clusterClient.setPartitions(masters(masters));
        clusterClient.connectionUpdates.set(0);
        return clusterClient;
    }

    /**
     * @param masters {@code host, firstSlot, lastSlot} of each master
     */
    private static Partitions masters(Object... masters) {

        Partitions partitions = new Partitions();

        for (int i = 0; i + 2 < masters.length; i += 3) {

            List<Integer> slots = new ArrayList<>();
            for (int slot = (Integer) masters[i + 1]; slot <= (Integer) masters[i + 2]; slot++) {
                slots.add(slot);
            }

            partitions.add(new RedisClusterNode(RedisURI.create((String) masters[i], 6379), "node-" + i, true, null, 0, 0, 0,
                    slots, Collections.singleton(RedisClusterNode.NodeFlag.UPSTREAM)));
        }

        partitions.updateCache();
        return partitions;
    }

    /**
     * A request to load the topology.
     */
    private static class TopologyLoad {

        final List<RedisURI> seeds;

        final boolean discovery;

        TopologyLoad(List<RedisURI> seeds, boolean discovery) {
            this.seeds = seeds;
            this.discovery = discovery;
        }

    }

    /**
     * Counts how often the topology is handed to the cluster connections. Topology loads are recorded and answered from
     * {@link #topologyViews}; a load without a prepared view fails.
     */
    private static class CountingClusterClient extends RedisClusterClient {

        final AtomicInteger connectionUpdates = new AtomicInteger();

        final List<TopologyLoad> topologyLoads = new ArrayList<>();

        final Deque<CompletionStage<Map<RedisURI, Partitions>>> topologyViews = new ArrayDeque<>();

        CountingClusterClient() {
            super(TestClientResources.get(), Collections.singletonList(RedisURI.create("redis://foo")));
        }

        @Override
        protected ClusterTopologyRefresh createTopologyRefresh() {
            return (seeds, connectTimeout, discovery) -> loadViews(seeds, discovery);
        }

        private CompletionStage<Map<RedisURI, Partitions>> loadViews(Iterable<RedisURI> seeds, boolean discovery) {

            List<RedisURI> uris = new ArrayList<>();
            seeds.forEach(uris::add);
            topologyLoads.add(new TopologyLoad(uris, discovery));

            CompletionStage<Map<RedisURI, Partitions>> views = topologyViews.poll();
            return views != null ? views : Futures.failed(new RedisException("No topology view"));
        }

        @Override
        protected void updatePartitionsInConnections() {
            connectionUpdates.incrementAndGet();
            super.updatePartitionsInConnections();
        }

    }

    private static void assertConnectFailure(CompletableFuture<?> future, RedisConnectionException lookupFailure) {

        Throwable error = catchThrowable(() -> future.get(5, TimeUnit.SECONDS));

        assertThat(error).isInstanceOf(ExecutionException.class);
        assertThat(error.getCause()).isInstanceOf(RedisConnectionException.class)
                .hasMessage("Unable to connect to [redis://foo]").hasCause(lookupFailure);
        assertThat(causeChain(error.getCause())).doesNotHaveAnyElementsOfTypes(CompletionException.class);
    }

    private static List<Throwable> causeChain(Throwable throwable) {

        List<Throwable> chain = new ArrayList<>();
        for (Throwable t = throwable; t != null && !chain.contains(t); t = t.getCause()) {
            chain.add(t);
        }
        return chain;
    }

}
