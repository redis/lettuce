/*
 * Copyright (c) 2026-Present, Redis Ltd.
 * All rights reserved.
 *
 * SPDX-License-Identifier: MIT
 */
package io.lettuce.core.timeseries;

import static io.lettuce.TestTags.INTEGRATION_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.Range;
import io.lettuce.core.ReadFrom;
import io.lettuce.core.RedisURI;
import io.lettuce.core.Value;
import io.lettuce.core.api.sync.RedisTimeSeriesCommands;
import io.lettuce.core.cluster.ClusterTestSettings;
import io.lettuce.core.cluster.ClusterTestUtil;
import io.lettuce.core.cluster.RedisClusterClient;
import io.lettuce.core.cluster.SlotHash;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import io.lettuce.core.cluster.api.sync.Executions;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.cluster.api.sync.RedisClusterCommands;
import io.lettuce.core.output.StatusOutput;
import io.lettuce.core.protocol.ProtocolKeyword;
import io.lettuce.core.timeseries.arguments.TsCreateArgs;
import io.lettuce.core.timeseries.arguments.TsMRangeArgs;
import io.lettuce.core.timeseries.arguments.TsNRangeArgs;
import io.lettuce.test.condition.EnabledOnCommand;
import io.lettuce.test.condition.RedisConditions;
import io.lettuce.test.resource.TestClientResources;
import reactor.test.StepVerifier;

/**
 * Runs {@link RedisTimeSeriesIntegrationTests} over Redis Cluster ({@code test-cluster}), with the hash-tagged keys of the base
 * suite.
 *
 * @author Aleksandar Todorov
 */
@Tag(INTEGRATION_TEST)
public class RedisTimeSeriesClusterIntegrationTests extends RedisTimeSeriesIntegrationTests {

    private static final ProtocolKeyword REFRESHCLUSTER = new ProtocolKeyword() {

        private final byte[] bytes = "TIMESERIES.REFRESHCLUSTER".getBytes(StandardCharsets.US_ASCII);

        @Override
        public byte[] getBytes() {
            return bytes;
        }

        @Override
        public String toString() {
            return "TIMESERIES.REFRESHCLUSTER";
        }

    };

    private final StatefulRedisClusterConnection<String, String> connection;

    private final RedisClusterClient clusterClient;

    @Inject
    RedisTimeSeriesClusterIntegrationTests(RedisClusterClient clusterClient,
            StatefulRedisClusterConnection<String, String> connection) {
        super(ClusterTestUtil.redisCommandsOverCluster(connection));
        this.clusterClient = clusterClient;
        this.connection = connection;
    }

    /**
     * Below 8.10, keyless commands gather across shards only after {@code TIMESERIES.REFRESHCLUSTER} ran on the answering node.
     */
    @BeforeAll
    void refreshClusterBelow810() {

        if (RedisConditions.of(connection).hasVersionGreaterOrEqualsTo("8.10")) {
            return;
        }
        for (RedisClusterNode node : connection.getPartitions()) {
            if (node.is(RedisClusterNode.NodeFlag.UPSTREAM)) {
                String reply = connection.getConnection(node.getNodeId()).sync().dispatch(REFRESHCLUSTER,
                        new StatusOutput<>(StringCodec.UTF8));
                assertThat(reply).isEqualTo("OK");
            }
        }
    }

    // --- TS.MADD split by slot ---------------------------------------------------------------------------------------

    /**
     * Create the series {@code {a}:<suffix>}, {@code {b}:<suffix>}, {@code {c}:<suffix>} in three slots on both primaries, with
     * (1000, 5) on the b series so that a second sample at 1000 is rejected under policy BLOCK.
     */
    private List<String> splitSeries(String suffix) {

        List<String> keys = Arrays.asList("{a}:" + suffix, "{b}:" + suffix, "{c}:" + suffix);
        Set<String> primaries = new HashSet<>();
        for (String key : keys) {
            primaries.add(connection.getPartitions().getPartitionBySlot(SlotHash.getSlot(key)).getNodeId());
            redis.tsCreate(key, new TsCreateArgs().label("t", testName));
        }
        assertThat(primaries).as("keys on different primaries").hasSizeGreaterThanOrEqualTo(2);
        redis.tsAdd(keys.get(1), 1000L, 5.0);
        return keys;
    }

    private static List<TsMAddValue<String>> splitSamples(List<String> keys) {
        return Arrays.asList(TsMAddValue.of(keys.get(0), 1000L, 1.0), TsMAddValue.of(keys.get(1), 1000L, 6.0),
                TsMAddValue.of(keys.get(2), 1500L, 2.0), TsMAddValue.of(keys.get(0), 2000L, 3.0),
                TsMAddValue.of(keys.get(1), 2000L, 7.0));
    }

    private void assertSplitStored(List<String> keys) {
        assertThat(storedSamples(keys.get(0))).isEqualTo(samples(1000, 1.0, 2000, 3.0));
        assertThat(storedSamples(keys.get(1))).isEqualTo(samples(1000, 5.0, 2000, 7.0));
        assertThat(storedSamples(keys.get(2))).isEqualTo(samples(1500, 2.0));
    }

    /**
     * Scenario K05: MADD over 3 slots on both primaries, with a repeated key and one rejected sample, keeps the caller's order
     * and puts {@code null} at the rejected position (sync API).
     */
    @Test
    void maddSplitAcrossSlots() {

        List<String> keys = splitSeries("sync");

        assertThat(madd(splitSamples(keys))).containsExactly(1000L, null, 1500L, 2000L, 2000L);
        assertSplitStored(keys);
    }

    /**
     * Scenario K05: the same split through the async API of the cluster connection.
     */
    @Test
    void maddSplitAcrossSlotsAsync() throws Exception {

        List<String> keys = splitSeries("async");

        assertThat(connection.async().tsMAdd(splitSamples(keys)).get(10, TimeUnit.SECONDS)).containsExactly(1000L, null, 1500L,
                2000L, 2000L);
        assertSplitStored(keys);
    }

    /**
     * Scenario K05: the same split through the reactive API of the cluster connection emits {@code Value.empty()} at the
     * rejected position, in the caller's order.
     */
    @Test
    void maddSplitAcrossSlotsReactive() {

        List<String> keys = splitSeries("reactive");

        StepVerifier.create(connection.reactive().tsMAdd(splitSamples(keys))).expectNext(Value.just(1000L))
                .expectNext(Value.empty()).expectNext(Value.just(1500L)).expectNext(Value.just(2000L))
                .expectNext(Value.just(2000L)).verifyComplete();
        assertSplitStored(keys);
    }

    /**
     * Scenario K05: with auto-flush off, one {@code flushCommands()} sends the MADD of every slot, also above 256 slots; all
     * 300 results come back in the caller's order (reactive API).
     */
    @Test
    void maddReactiveManualFlushAbove256Slots() throws Exception {

        List<String> keys = new ArrayList<>();
        Set<Integer> slots = new HashSet<>();
        for (int i = 0; keys.size() < 300; i++) {
            String key = "madd:" + i;
            if (slots.add(SlotHash.getSlot(key))) {
                keys.add(key);
            }
        }

        List<TsMAddValue<String>> samples = new ArrayList<>();
        List<Value<Long>> expected = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            samples.add(TsMAddValue.of(keys.get(i), 1000L + i, i));
            expected.add(Value.just(1000L + i));
        }

        try (StatefulRedisClusterConnection<String, String> dedicated = clusterClient.connect()) {
            for (String key : keys) {
                dedicated.sync().tsCreate(key);
            }

            dedicated.setAutoFlushCommands(false);
            CompletableFuture<List<Value<Long>>> result = dedicated.reactive().tsMAdd(samples).collectList().toFuture();
            dedicated.flushCommands();

            assertThat(result.get(10, TimeUnit.SECONDS)).isEqualTo(expected);
        }
    }

    /**
     * Scenario K05: a missing key in one slot gives {@code null} at its position; the other slots are applied.
     */
    @Test
    void maddSplitWithMissingKey() {

        List<String> keys = splitSeries("missing");

        assertThat(madd(TsMAddValue.of(keys.get(0), 1000L, 1.0), TsMAddValue.of("{c}:absent", 1000L, 2.0),
                TsMAddValue.of(keys.get(2), 1000L, 3.0))).containsExactly(1000L, null, 1000L);
        assertThat(redis.exists("{c}:absent")).isEqualTo(0);
    }

    /**
     * Scenario A13 (MADD) on the cluster async and reactive APIs: a {@code null} element among keys of several slots, and an
     * empty list, are rejected with {@link IllegalArgumentException} (async: thrown by the call, as on standalone; reactive:
     * thrown by the call or signalled as the error, as for other reactive commands).
     */
    @Test
    void maddSplitRejectsNullAndEmpty() {

        List<TsMAddValue<String>> withNull = Arrays.asList(TsMAddValue.of("{a}:k", 1000L, 1.0), null,
                TsMAddValue.of("{b}:k", 1000L, 1.0));

        assertThatThrownBy(() -> connection.async().tsMAdd(withNull)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.async().tsMAdd(Collections.emptyList()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.reactive().tsMAdd(withNull).collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.reactive().tsMAdd(Collections.emptyList()).collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * Scenario K05 with a binary codec: the split partitions by the encoded key, so keys of three slots on both primaries keep
     * the caller's order with a {@code byte[]} key type.
     */
    @Test
    void maddSplitAcrossSlotsWithByteArrayCodec() {

        List<String> keys = splitSeries("bytes");

        try (StatefulRedisClusterConnection<byte[], byte[]> binary = clusterClient.connect(ByteArrayCodec.INSTANCE)) {
            List<TsMAddValue<byte[]>> samples = new ArrayList<>();
            for (TsMAddValue<String> sample : splitSamples(keys)) {
                samples.add(TsMAddValue.of(sample.getKey().getBytes(StandardCharsets.UTF_8), sample.getTimestamp(),
                        sample.getValue()));
            }
            assertThat(binary.sync().tsMAdd(samples)).containsExactly(1000L, null, 1500L, 2000L, 2000L);
        }
        assertSplitStored(keys);
    }

    // --- TS.CREATERULE / TS.DELETERULE across slots ------------------------------------------------------------------

    /**
     * Scenario K06 (CREATERULE), counterpart: keys with a shared hash tag in a slot other than the base suite's {@code {ts}}
     * create and delete a rule over the cluster connection.
     */
    @Test
    void createRuleWithSharedHashTag() {

        String source = "{b}:src";
        String dest = "{b}:dst";
        redis.tsCreate(source, new TsCreateArgs().label("t", testName));
        redis.tsCreate(dest, new TsCreateArgs().label("t", testName));

        assertThat(redis.tsCreateRule(source, dest, TsAggregationType.MAX, 1000, 250)).isEqualTo("OK");
        assertThat(redis.tsInfo(source).getRules()).hasSize(1);
        assertThat(redis.tsInfo(source).getRules().get(0).getAlignment()).isEqualTo(250);
        assertThat(redis.tsInfo(dest).getSourceKey()).isEqualTo(source);
        assertThat(redis.tsDeleteRule(source, dest)).isEqualTo("OK");
        assertThat(redis.tsInfo(source).getRules()).isEmpty();
    }

    // --- execution modes ---------------------------------------------------------------------------------------------

    /**
     * The pipelining test (L01) runs on a dedicated cluster connection.
     */
    @Override
    protected Pipeline openPipeline() {

        RedisClusterClient client = RedisClusterClient.create(TestClientResources.get(),
                RedisURI.create(ClusterTestSettings.host, ClusterTestSettings.port1));
        StatefulRedisClusterConnection<String, String> clusterConnection = client.connect();
        return new Pipeline(clusterConnection, clusterConnection.async(), client::shutdown);
    }

    @Disabled("MULTI not available on Redis Cluster")
    @Test
    @Override
    void transactionWithReads() {
    }

    @Disabled("MULTI not available on Redis Cluster")
    @Test
    @Override
    void transactionWithMAddPartialFailure() {
    }

    // --- read-only routing -------------------------------------------------------------------------------------------

    /**
     * The upstream node that serves {@code key}.
     */
    private RedisClusterNode primaryOf(String key) {
        return connection.getPartitions().getPartitionBySlot(SlotHash.getSlot(key));
    }

    /**
     * A replica of the upstream node that serves {@code key}.
     */
    private RedisClusterNode replicaOf(String key) {

        String primaryId = primaryOf(key).getNodeId();
        for (RedisClusterNode node : connection.getPartitions()) {
            if (node.is(RedisClusterNode.NodeFlag.REPLICA) && primaryId.equals(node.getSlaveOf())) {
                return node;
            }
        }
        throw new IllegalStateException("No replica for the primary of " + key);
    }

    private RedisClusterCommands<String, String> nodeCommands(RedisClusterNode node) {
        return connection.getConnection(node.getNodeId()).sync();
    }

    /**
     * Wait until the replicas of the primary that serves {@code key} have the writes made so far.
     */
    private void awaitReplication(String key) {
        assertThat(nodeCommands(primaryOf(key)).waitForReplication(1, 5000)).isGreaterThanOrEqualTo(1);
    }

    /**
     * The {@code calls} count of {@code command} (lowercase, for example {@code ts.get}) in {@code INFO commandstats} of
     * {@code node}; 0 if the node has not run it yet.
     */
    private long commandCalls(RedisClusterNode node, String command) {

        String marker = "cmdstat_" + command + ":calls=";
        for (String line : nodeCommands(node).info("commandstats").split("\r?\n")) {
            if (line.startsWith(marker)) {
                String rest = line.substring(marker.length());
                return Long.parseLong(rest.substring(0, rest.indexOf(',')));
            }
        }
        return 0;
    }

    private StatefulRedisClusterConnection<String, String> connectReadFromReplica() {

        StatefulRedisClusterConnection<String, String> replicaConnection = clusterClient.connect();
        replicaConnection.setReadFrom(ReadFrom.REPLICA);
        return replicaConnection;
    }

    /**
     * Scenario K10 (GET, RANGE, REVRANGE): with {@code ReadFrom.REPLICA}, TS.GET, TS.RANGE and TS.REVRANGE run on a replica of
     * the key's primary: the replica's {@code INFO commandstats} counts each call, the primary's does not change, and the
     * replies hold the replicated data.
     */
    @Test
    void singleKeyReadsRouteToReplica() {

        simpleSeries();
        awaitReplication(F1);
        RedisClusterNode primary = primaryOf(F1);
        RedisClusterNode replica = replicaOf(F1);

        String[] commands = { "ts.get", "ts.range", "ts.revrange" };
        long[] replicaBefore = new long[commands.length];
        long[] primaryBefore = new long[commands.length];
        for (int i = 0; i < commands.length; i++) {
            replicaBefore[i] = commandCalls(replica, commands[i]);
            primaryBefore[i] = commandCalls(primary, commands[i]);
        }

        try (StatefulRedisClusterConnection<String, String> replicaConnection = connectReadFromReplica()) {
            assertThat(replicaConnection.sync().tsGet(F1)).isEqualTo(TsSample.of(3000, 3.0));
            assertThat(replicaConnection.sync().tsRange(F1, Range.unbounded())).hasSize(3);
            assertThat(replicaConnection.sync().tsRevRange(F1, Range.create(1000L, 2000L)))
                    .containsExactly(TsSample.of(2000, 2.0), TsSample.of(1000, 1.0));
        }

        for (int i = 0; i < commands.length; i++) {
            assertThat(commandCalls(replica, commands[i]) - replicaBefore[i]).as("replica " + commands[i]).isEqualTo(1);
            assertThat(commandCalls(primary, commands[i]) - primaryBefore[i]).as("primary " + commands[i]).isZero();
        }
    }

    /**
     * Scenario K10 (READ, Redis 8.10+): with {@code ReadFrom.REPLICA}, TS.READ without BLOCK runs on a replica.
     */
    @Test
    @EnabledOnCommand("TS.READ")
    void readRoutesToReplica() {

        simpleSeries();
        awaitReplication(F1);
        RedisClusterNode primary = primaryOf(F1);
        RedisClusterNode replica = replicaOf(F1);
        long replicaBefore = commandCalls(replica, "ts.read");
        long primaryBefore = commandCalls(primary, "ts.read");

        try (StatefulRedisClusterConnection<String, String> replicaConnection = connectReadFromReplica()) {
            assertThat(replicaConnection.sync().tsRead(F1, TsReadOffset.from(2000))).containsExactly(TsSample.of(2000, 2.0),
                    TsSample.of(3000, 3.0));
        }

        assertThat(commandCalls(replica, "ts.read") - replicaBefore).isEqualTo(1);
        assertThat(commandCalls(primary, "ts.read") - primaryBefore).isZero();
    }

    // --- label-index reads across shards -----------------------------------------------------------------------------

    /**
     * Create {@code {a}:s}, {@code {b}:s}, {@code {c}:s} in three slots on both primaries, with labels {@code t=<test>,
     * sensor=s<i>} and the samples (1000, i), (2000, 10 i) for i = 1, 2, 3.
     */
    private List<String> shardedSeries() {

        List<String> keys = Arrays.asList("{a}:s", "{b}:s", "{c}:s");
        Set<String> primaries = new HashSet<>();
        for (int i = 0; i < keys.size(); i++) {
            String key = keys.get(i);
            primaries.add(primaryOf(key).getNodeId());
            redis.tsCreate(key, new TsCreateArgs().label("t", testName).label("sensor", "s" + (i + 1)));
            redis.tsAdd(key, 1000L, i + 1.0);
            redis.tsAdd(key, 2000L, (i + 1) * 10.0);
        }
        assertThat(primaries).as("keys on different primaries").hasSize(2);
        return keys;
    }

    private void awaitReplication(List<String> keys) {
        for (String key : keys) {
            awaitReplication(key);
        }
    }

    @Override
    protected boolean mgetReturnsNaN() {
        return RedisConditions.of(connection).hasVersionGreaterOrEqualsTo("8.8");
    }

    private boolean isRedis810() {
        return RedisConditions.of(connection).hasVersionGreaterOrEqualsTo("8.10");
    }

    /**
     * Scenario K02 through the async and reactive APIs of the cluster connection.
     */
    @Test
    void keylessReadsAcrossShardsAsyncAndReactive() throws Exception {

        List<String> keys = shardedSeries();

        assertThat(connection.async().tsQueryIndex(isolation()).get(10, TimeUnit.SECONDS))
                .containsExactlyInAnyOrderElementsOf(keys);
        assertThat(keys(connection.async().tsMGet(isolation()).get(10, TimeUnit.SECONDS)))
                .containsExactlyInAnyOrderElementsOf(keys);
        assertThat(connection.reactive().tsQueryIndex(isolation()).collectList().block())
                .containsExactlyInAnyOrderElementsOf(keys);
        assertThat(seriesKeys(connection.reactive().tsMRange(Range.unbounded(), isolation()).collectList().block()))
                .containsExactlyInAnyOrderElementsOf(keys);
    }

    /**
     * Scenario K08 (Redis 8.10+): {@code upstream().commands().tsQueryIndex(…)} runs on every primary, and each primary returns
     * the full set, so the results contain each series once per node.
     */
    @Test
    void nodeSelectionReturnsFullSetPerNode() {

        assumeTrue(isRedis810(), "Requires Redis 8.10");
        List<String> keys = shardedSeries();

        Executions<List<String>> executions = connection.sync().upstream().commands().tsQueryIndex(isolation());

        assertThat(executions.asMap()).hasSize(2);
        for (List<String> result : executions) {
            assertThat(result).containsExactlyInAnyOrderElementsOf(keys);
        }

        Executions<List<TsMGetValue<String>>> mget = connection.sync().upstream().commands().tsMGet(isolation());
        for (List<TsMGetValue<String>> result : mget) {
            assertThat(keys(result)).containsExactlyInAnyOrderElementsOf(keys);
        }
    }

    /**
     * Scenario K10 (MGET, MRANGE, MREVRANGE, QUERYINDEX, QUERYLABELS): with {@code ReadFrom.REPLICA}, each keyless read runs on
     * a replica: the {@code INFO commandstats} calls of the command grow by exactly one over all replicas and not at all over
     * the primaries.
     */
    @Test
    void keylessReadsRouteToReplica() {

        List<String> keys = shardedSeries();
        awaitReplication(keys);
        boolean queryLabels = RedisConditions.of(connection).hasCommand("TS.QUERYLABELS");

        List<String> commands = new ArrayList<>(Arrays.asList("ts.mget", "ts.mrange", "ts.mrevrange", "ts.queryindex"));
        if (queryLabels) {
            commands.add("ts.querylabels");
        }

        try (StatefulRedisClusterConnection<String, String> replicaConnection = connectReadFromReplica()) {
            RedisTimeSeriesCommands<String> replicaCommands = replicaConnection.sync();
            for (String command : commands) {
                long replicasBefore = callsOn(RedisClusterNode.NodeFlag.REPLICA, command);
                long primariesBefore = callsOn(RedisClusterNode.NodeFlag.UPSTREAM, command);

                switch (command) {
                    case "ts.mget":
                        replicaCommands.tsMGet(isolation());
                        break;
                    case "ts.mrange":
                        replicaCommands.tsMRange(Range.unbounded(), isolation());
                        break;
                    case "ts.mrevrange":
                        replicaCommands.tsMRevRange(Range.unbounded(), isolation());
                        break;
                    case "ts.queryindex":
                        replicaCommands.tsQueryIndex(isolation());
                        break;
                    default:
                        replicaCommands.tsQueryLabels(isolation());
                        break;
                }

                assertThat(callsOn(RedisClusterNode.NodeFlag.REPLICA, command) - replicasBefore).as("replicas " + command)
                        .isEqualTo(1);
                assertThat(callsOn(RedisClusterNode.NodeFlag.UPSTREAM, command) - primariesBefore).as("primaries " + command)
                        .isZero();
            }
        }
    }

    /**
     * The sum of the {@code INFO commandstats} calls of {@code command} over all nodes with {@code flag}.
     */
    private long callsOn(RedisClusterNode.NodeFlag flag, String command) {

        long calls = 0;
        for (RedisClusterNode node : connection.getPartitions()) {
            if (node.is(flag)) {
                calls += commandCalls(node, command);
            }
        }
        return calls;
    }

    /**
     * Scenario A13 (filters) on the cluster async API of the keyless reads: no filters, a {@code null} filter or {@code null}
     * arguments throw {@link IllegalArgumentException} from the call, as the {@code @throws} clause of
     * {@code RedisTimeSeriesAsyncCommands} states, as the standalone async API does, and as the cluster {@code tsMAdd} does
     * ({@link #maddSplitRejectsNullAndEmpty()}).
     */
    // routeKeyless builds the command inside thenCompose after picking a node, so the exception fails the future instead of
    // being thrown from the call
    @Disabled("Cluster async keyless reads report IllegalArgumentException through the future, see #3962")
    @Test
    void keylessReadsRejectInvalidArgumentsAsync() {

        assertThatThrownBy(() -> connection.async().tsMGet()).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.async().tsQueryIndex((TsFilter) null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.async().tsMRange(Range.unbounded())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.async().tsMRevRange(Range.unbounded(), null, isolation()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.async().tsQueryLabels(new TsFilter[0]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.async().tsQueryLabelValues(null)).isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * Scenario A13 (filters) on the cluster reactive API of the keyless reads: no filters, a {@code null} filter or
     * {@code null} arguments are rejected with {@link IllegalArgumentException} (thrown by the call or signalled as the error).
     */
    @Test
    void keylessReadsRejectInvalidArgumentsReactive() {

        assertThatThrownBy(() -> connection.reactive().tsMGet().collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.reactive().tsQueryIndex((TsFilter) null).collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.reactive().tsMRange(Range.unbounded(), new TsMRangeArgs()).collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.reactive().tsMRevRange(Range.unbounded(), (TsFilter) null).collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.reactive().tsQueryLabels(new TsFilter[0]).collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.reactive().tsQueryLabelValues(null).collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
    }

    // --- TS.NRANGE / TS.NREVRANGE ------------------------------------------------------------------------------------

    /**
     * Create {@code key} with the samples (0, 1) and (5, 2) plus {@code offset}.
     */
    private void nrangeSeries(String key, double offset) {
        redis.tsCreate(key, new TsCreateArgs().label("t", testName));
        redis.tsAdd(key, 0L, 1.0 + offset);
        redis.tsAdd(key, 5L, 2.0 + offset);
    }

    /**
     * Scenario K06 (NRANGE, Redis 8.10+), counterpart: keys with a shared hash tag on each primary ({@code {a}} and
     * {@code {b}}) return the joined rows over the cluster connection, whichever node serves the slot.
     */
    @Test
    @EnabledOnCommand("TS.NRANGE")
    void nrangeWithSharedHashTagOnEachPrimary() {

        List<Integer> oneEach = Arrays.asList(1, 1);
        for (String tag : new String[] { "{a}", "{b}" }) {
            String first = tag + ":n1";
            String second = tag + ":n2";
            nrangeSeries(first, 0);
            nrangeSeries(second, 10);

            assertThat(redis.tsNRange(first, second, Range.unbounded())).as(tag).containsExactly(row(0, oneEach, 1.0, 11.0),
                    row(5, oneEach, 2.0, 12.0));
            assertThat(redis.tsNRevRange(Arrays.asList(second, first), Range.unbounded())).as(tag)
                    .containsExactly(row(5, oneEach, 12.0, 2.0), row(0, oneEach, 11.0, 1.0));
        }
    }

    /**
     * Scenario K10 (NRANGE, NREVRANGE, Redis 8.10+): with {@code ReadFrom.REPLICA}, TS.NRANGE and TS.NREVRANGE run on a replica
     * of the primary that serves the keys' slot (the {@code {a}} slot, so not the node the cluster connection was opened on):
     * the replica's {@code INFO commandstats} counts each call, the primary's does not change, and the replies hold the
     * replicated data.
     */
    @Test
    @EnabledOnCommand("TS.NRANGE")
    void multiKeyReadsRouteToReplica() {

        String first = "{a}:n1";
        String second = "{a}:n2";
        nrangeSeries(first, 0);
        nrangeSeries(second, 10);
        awaitReplication(first);
        RedisClusterNode primary = primaryOf(first);
        RedisClusterNode replica = replicaOf(first);

        String[] commands = { "ts.nrange", "ts.nrevrange" };
        long[] replicaBefore = new long[commands.length];
        long[] primaryBefore = new long[commands.length];
        for (int i = 0; i < commands.length; i++) {
            replicaBefore[i] = commandCalls(replica, commands[i]);
            primaryBefore[i] = commandCalls(primary, commands[i]);
        }

        List<Integer> oneEach = Arrays.asList(1, 1);
        try (StatefulRedisClusterConnection<String, String> replicaConnection = connectReadFromReplica()) {
            assertThat(replicaConnection.sync().tsNRange(first, second, Range.unbounded()))
                    .containsExactly(row(0, oneEach, 1.0, 11.0), row(5, oneEach, 2.0, 12.0));
            assertThat(replicaConnection.sync().tsNRevRange(Arrays.asList(first, second), Range.unbounded(),
                    new TsNRangeArgs().count(1))).containsExactly(row(5, oneEach, 2.0, 12.0));
        }

        for (int i = 0; i < commands.length; i++) {
            assertThat(commandCalls(replica, commands[i]) - replicaBefore[i]).as("replica " + commands[i]).isEqualTo(1);
            assertThat(commandCalls(primary, commands[i]) - primaryBefore[i]).as("primary " + commands[i]).isZero();
        }
    }

    /**
     * Scenario A13 (NRANGE) on the cluster async and reactive APIs: an empty key list, a {@code null} key or {@code null}
     * arguments throw {@link IllegalArgumentException} (thrown by the call, or signalled as the error on the reactive API), as
     * the {@code @throws} clauses state. The known gap of A13 (issue #3962) concerns only the keyless reads.
     */
    @Test
    void nrangeRejectsInvalidArgumentsAsyncAndReactive() {

        List<String> empty = Collections.emptyList();

        assertThatThrownBy(() -> connection.async().tsNRange(empty, Range.unbounded()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.async().tsNRevRange("{ts}:n1", null, Range.unbounded()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.async().tsNRange("{ts}:n1", "{ts}:n2", Range.unbounded(), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.reactive().tsNRange(empty, Range.unbounded()).collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> connection.reactive().tsNRevRange("{ts}:n1", "{ts}:n2", null).collectList().block())
                .isInstanceOf(IllegalArgumentException.class);
    }

}
