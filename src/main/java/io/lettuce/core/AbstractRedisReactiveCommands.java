/*
 * Copyright 2011-Present, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 *
 * This file contains contributions from third-party contributors
 * licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.lettuce.core;

import io.lettuce.core.GeoArgs.Unit;
import io.lettuce.core.api.StatefulConnection;
import io.lettuce.core.api.reactive.*;
import io.lettuce.core.array.*;
import io.lettuce.core.probabilistic.BfInfoValue;
import io.lettuce.core.probabilistic.IncrementPair;
import io.lettuce.core.probabilistic.arguments.BfInsertArgs;
import io.lettuce.core.probabilistic.arguments.BfReserveArgs;
import io.lettuce.core.probabilistic.CfInfoValue;
import io.lettuce.core.probabilistic.CMSInfoValue;
import io.lettuce.core.probabilistic.CmsCellSize;
import io.lettuce.core.probabilistic.MergePair;
import io.lettuce.core.probabilistic.TDigestInfoValue;
import io.lettuce.core.probabilistic.ScanDumpValue;
import io.lettuce.core.probabilistic.arguments.CfInsertArgs;
import io.lettuce.core.probabilistic.arguments.CfReserveArgs;
import io.lettuce.core.cluster.api.reactive.RedisClusterReactiveCommands;
import io.lettuce.core.cluster.models.partitions.ClusterPartitionParser;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;
import io.lettuce.core.codec.Base16;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.internal.LettuceAssert;
import io.lettuce.core.json.JsonParser;
import io.lettuce.core.json.JsonPath;
import io.lettuce.core.json.JsonType;
import io.lettuce.core.json.JsonValue;
import io.lettuce.core.json.arguments.JsonGetArgs;
import io.lettuce.core.json.arguments.JsonMsetArgs;
import io.lettuce.core.json.arguments.JsonRangeArgs;
import io.lettuce.core.json.arguments.JsonSetArgs;
import io.lettuce.core.models.stream.ClaimedMessages;
import io.lettuce.core.models.stream.PendingMessage;
import io.lettuce.core.models.stream.PendingMessages;
import io.lettuce.core.models.stream.StreamEntryDeletionResult;
import io.lettuce.core.output.CommandOutput;
import io.lettuce.core.output.KeyStreamingChannel;
import io.lettuce.core.output.KeyValueStreamingChannel;
import io.lettuce.core.output.ScoredValueStreamingChannel;
import io.lettuce.core.output.ValueStreamingChannel;
import io.lettuce.core.probabilistic.TopKInfoValue;
import io.lettuce.core.probabilistic.TopKListValue;
import io.lettuce.core.probabilistic.arguments.TDigestMergeArgs;
import io.lettuce.core.probabilistic.arguments.TopKReserveArgs;
import io.lettuce.core.protocol.Command;
import io.lettuce.core.protocol.CommandArgs;
import io.lettuce.core.protocol.CommandType;
import io.lettuce.core.protocol.ProtocolKeyword;
import io.lettuce.core.protocol.RedisCommand;
import io.lettuce.core.protocol.TracedCommand;
import io.lettuce.core.resource.ClientResources;
import io.lettuce.core.search.AggregationReply;
import io.lettuce.core.search.AggregationReply.Cursor;

import io.lettuce.core.search.HybridReply;
import io.lettuce.core.search.SearchReply;
import io.lettuce.core.search.SpellCheckResult;
import io.lettuce.core.search.Suggestion;
import io.lettuce.core.search.arguments.AggregateArgs;
import io.lettuce.core.search.arguments.CreateArgs;
import io.lettuce.core.search.arguments.ExplainArgs;
import io.lettuce.core.search.arguments.FieldArgs;
import io.lettuce.core.search.arguments.hybrid.HybridArgs;
import io.lettuce.core.search.arguments.SearchArgs;
import io.lettuce.core.search.arguments.SpellCheckArgs;
import io.lettuce.core.search.arguments.SugAddArgs;
import io.lettuce.core.search.arguments.SugGetArgs;
import io.lettuce.core.search.arguments.SynUpdateArgs;
import io.lettuce.core.timeseries.TsAggregation;
import io.lettuce.core.timeseries.TsFilter;
import io.lettuce.core.timeseries.TsInfoValue;
import io.lettuce.core.timeseries.TsMAddValue;
import io.lettuce.core.timeseries.TsMGetValue;
import io.lettuce.core.timeseries.TsNRangeRow;
import io.lettuce.core.timeseries.TsReadOffset;
import io.lettuce.core.timeseries.TsSample;
import io.lettuce.core.timeseries.TsSeries;
import io.lettuce.core.timeseries.arguments.TsAddArgs;
import io.lettuce.core.timeseries.arguments.TsAlterArgs;
import io.lettuce.core.timeseries.arguments.TsCreateArgs;
import io.lettuce.core.timeseries.arguments.TsIncrByArgs;
import io.lettuce.core.timeseries.arguments.TsMGetArgs;
import io.lettuce.core.timeseries.arguments.TsMRangeArgs;
import io.lettuce.core.timeseries.arguments.TsNRangeArgs;
import io.lettuce.core.timeseries.arguments.TsRangeArgs;
import io.lettuce.core.timeseries.arguments.TsReadArgs;
import io.lettuce.core.tracing.TraceContext;
import io.lettuce.core.tracing.TraceContextProvider;
import io.lettuce.core.vector.RawVector;
import io.lettuce.core.vector.VSimScoreAttribs;
import io.lettuce.core.vector.VectorMetadata;
import io.netty.util.concurrent.EventExecutorGroup;
import io.netty.util.concurrent.ImmediateEventExecutor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;
import reactor.util.context.ContextView;

import java.time.Duration;
import java.time.Instant;
import java.util.AbstractMap;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.Set;
import java.util.function.Supplier;

import static io.lettuce.core.ClientOptions.DEFAULT_JSON_PARSER;
import static io.lettuce.core.protocol.CommandType.EXEC;
import static io.lettuce.core.protocol.CommandType.GEORADIUSBYMEMBER_RO;
import static io.lettuce.core.protocol.CommandType.GEORADIUS_RO;

/**
 * A reactive and thread-safe API for a Redis connection.
 *
 * @param <K> Key type.
 * @param <V> Value type.
 * @author Mark Paluch
 * @author Nikolai Perevozchikov
 * @author Tugdual Grall
 * @author dengliming
 * @author Andrey Shlykov
 * @author Ali Takavci
 * @author Tihomir Mateev
 * @author SeugnSu Kim
 * @author Yordan Tsintsov
 * @author dae won
 * @since 4.0
 */
public abstract class AbstractRedisReactiveCommands<K, V>
        implements RedisAclReactiveCommands<K, V>, RedisHashReactiveCommands<K, V>, RedisKeyReactiveCommands<K, V>,
        RedisStringReactiveCommands<K, V>, RedisListReactiveCommands<K, V>, RedisSetReactiveCommands<K, V>,
        RedisSortedSetReactiveCommands<K, V>, RedisScriptingReactiveCommands<K, V>, RedisServerReactiveCommands<K, V>,
        RedisHLLReactiveCommands<K, V>, BaseRedisReactiveCommands<K, V>, RedisTransactionalReactiveCommands<K, V>,
        RedisGeoReactiveCommands<K, V>, RedisClusterReactiveCommands<K, V>, RedisJsonReactiveCommands<K, V>,
        RedisVectorSetReactiveCommands<K, V>, RediSearchReactiveCommands<K>, RedisArrayReactiveCommands<K, V>,
        RedisBloomFilterReactiveCommands<K, V>, RedisCuckooFilterReactiveCommands<K, V>, RedisTopKReactiveCommands<K, V>,
        RedisCMSReactiveCommands<K, V>, RedisTDigestReactiveCommands<K, V>, RedisTimeSeriesReactiveCommands<K> {

    private final StatefulConnection<K, V> connection;

    private final RedisCommandBuilder<K, V> commandBuilder;

    private final RedisJsonCommandBuilder<K, V> jsonCommandBuilder;

    private final RediSearchCommandBuilder<K, V> searchCommandBuilder;

    private final RedisVectorSetCommandBuilder<K, V> vectorSetCommandBuilder;

    private final RedisArrayCommandBuilder<K, V> arrayCommandBuilder;

    private final RedisBloomFilterCommandBuilder<K, V> bloomFilterCommandBuilder;

    private final RedisCuckooFilterCommandBuilder<K, V> cuckooFilterCommandBuilder;

    private final RedisTopKCommandBuilder<K, V> topKCommandBuilder;

    private final RedisCMSCommandBuilder<K, V> cmsCommandBuilder;

    private final RedisTDigestCommandBuilder<K, V> tDigestCommandBuilder;

    private final RedisTimeSeriesCommandBuilder<K, V> timeSeriesCommandBuilder;

    private final Supplier<JsonParser> parser;

    private final ClientResources clientResources;

    private final boolean tracingEnabled;

    private volatile EventExecutorGroup scheduler;

    /**
     * Read-only {@link Map} view of a Reactor {@link ContextView}, used to pass the subscriber context to
     * {@link TraceContextProvider#getTraceContextAsync(Map)}. Lookups delegate to the {@link ContextView} without copying;
     * {@link #entrySet()} is not supported.
     */
    static class ContextViewMapAdapter extends AbstractMap<Object, Object> {

        private final ContextView ctx;

        public ContextViewMapAdapter(ContextView ctx) {
            this.ctx = ctx;
        }

        @Override
        public Object get(Object key) {
            return ctx.hasKey(key) ? ctx.get(key) : null;
        }

        @Override
        public boolean containsKey(Object key) {
            return ctx.hasKey(key);
        }

        @Override
        public Set<Entry<Object, Object>> entrySet() {
            // no need to implement, just for the sake of AbstractMap contract
            throw new UnsupportedOperationException();
        }

    }

    /**
     * Initialize a new instance.
     *
     * @param connection the connection to operate on.
     * @param codec the codec for command encoding.
     * @param parser the implementation of the {@link JsonParser} to use
     */
    public AbstractRedisReactiveCommands(StatefulConnection<K, V> connection, RedisCodec<K, V> codec,
            Supplier<JsonParser> parser) {
        this.connection = connection;
        this.parser = parser;
        this.commandBuilder = new RedisCommandBuilder<>(codec);
        this.jsonCommandBuilder = new RedisJsonCommandBuilder<>(codec, parser);
        this.vectorSetCommandBuilder = new RedisVectorSetCommandBuilder<>(codec, parser);
        this.searchCommandBuilder = new RediSearchCommandBuilder<>(codec);
        this.arrayCommandBuilder = new RedisArrayCommandBuilder<>(codec);
        this.bloomFilterCommandBuilder = new RedisBloomFilterCommandBuilder<>(codec);
        this.cuckooFilterCommandBuilder = new RedisCuckooFilterCommandBuilder<>(codec);
        this.topKCommandBuilder = new RedisTopKCommandBuilder<>(codec);
        this.cmsCommandBuilder = new RedisCMSCommandBuilder<>(codec);
        this.tDigestCommandBuilder = new RedisTDigestCommandBuilder<>(codec);
        this.timeSeriesCommandBuilder = new RedisTimeSeriesCommandBuilder<>(codec);
        this.clientResources = connection.getResources();
        this.tracingEnabled = clientResources.tracing().isEnabled();
    }

    /**
     * Initialize a new instance.
     *
     * @param connection the connection to operate on.
     * @param codec the codec for command encoding.
     */
    public AbstractRedisReactiveCommands(StatefulConnection<K, V> connection, RedisCodec<K, V> codec) {
        this(connection, codec, DEFAULT_JSON_PARSER);
    }

    private EventExecutorGroup getScheduler() {

        EventExecutorGroup scheduler = this.scheduler;
        if (scheduler != null) {
            return scheduler;
        }

        EventExecutorGroup schedulerToUse = ImmediateEventExecutor.INSTANCE;

        if (connection.getOptions().isPublishOnScheduler()) {
            schedulerToUse = connection.getResources().eventExecutorGroup();
        }

        return this.scheduler = schedulerToUse;
    }

    @Override
    public JsonParser getJsonParser() {
        return parser.get();
    }

    @Override
    public Mono<Set<AclCategory>> aclCat() {
        return createMono(commandBuilder::aclCat);
    }

    @Override
    public Mono<Set<CommandType>> aclCat(AclCategory category) {
        return createMono(() -> commandBuilder.aclCat(category));
    }

    @Override
    public Mono<Long> aclDeluser(String... usernames) {
        return createMono(() -> commandBuilder.aclDeluser(usernames));
    }

    @Override
    public Mono<String> aclDryRun(String username, String command, String... args) {
        return createMono(() -> commandBuilder.aclDryRun(username, command, args));
    }

    @Override
    public Mono<String> aclDryRun(String username, RedisCommand<K, V, ?> command) {
        return createMono(() -> commandBuilder.aclDryRun(username, command));
    }

    @Override
    public Mono<String> aclGenpass() {
        return createMono(commandBuilder::aclGenpass);
    }

    @Override
    public Mono<String> aclGenpass(int bits) {
        return createMono(() -> commandBuilder.aclGenpass(bits));
    }

    @Override
    public Mono<List<Object>> aclGetuser(String username) {
        return createMono(() -> commandBuilder.aclGetuser(username));
    }

    @Override
    public Flux<String> aclList() {
        return createDissolvingFlux(commandBuilder::aclList);
    }

    @Override
    public Mono<String> aclLoad() {
        return createMono(commandBuilder::aclLoad);
    }

    @Override
    public Flux<Map<String, Object>> aclLog() {
        return createDissolvingFlux(commandBuilder::aclLog);
    }

    @Override
    public Flux<Map<String, Object>> aclLog(int count) {
        return createDissolvingFlux(() -> commandBuilder.aclLog(count));
    }

    @Override
    public Mono<String> aclLogReset() {
        return createMono(commandBuilder::aclLogReset);
    }

    @Override
    public Mono<String> aclSave() {
        return createMono(commandBuilder::aclSave);
    }

    @Override
    public Mono<String> aclSetuser(String username, AclSetuserArgs args) {
        return createMono(() -> commandBuilder.aclSetuser(username, args));
    }

    @Override
    public Flux<String> aclUsers() {
        return createDissolvingFlux(commandBuilder::aclUsers);
    }

    @Override
    public Mono<String> aclWhoami() {
        return createMono(commandBuilder::aclWhoami);
    }

    @Override
    public Mono<Long> append(K key, V value) {
        return createMono(() -> commandBuilder.append(key, value));
    }

    @Override
    public Mono<String> asking() {
        return createMono(commandBuilder::asking);
    }

    @Override
    public Mono<String> auth(CharSequence password) {
        return createMono(() -> commandBuilder.auth(password));
    }

    @Override
    public Mono<String> auth(String username, CharSequence password) {
        return createMono(() -> commandBuilder.auth(username, password));
    }

    @Override
    public Mono<String> bgrewriteaof() {
        return createMono(commandBuilder::bgrewriteaof);
    }

    @Override
    public Mono<String> bgsave() {
        return createMono(commandBuilder::bgsave);
    }

    @Override
    public Mono<Long> bitcount(K key) {
        return createMono(() -> commandBuilder.bitcount(key));
    }

    @Override
    public Mono<Long> bitcount(K key, long start, long end) {
        return createMono(() -> commandBuilder.bitcount(key, start, end));
    }

    @Override
    public Flux<Value<Long>> bitfield(K key, BitFieldArgs args) {
        return createDissolvingFlux(() -> commandBuilder.bitfieldValue(key, args));
    }

    @Override
    public Mono<Long> bitopAnd(K destination, K... keys) {
        return createMono(() -> commandBuilder.bitopAnd(destination, keys));
    }

    @Override
    public Mono<Long> bitopNot(K destination, K source) {
        return createMono(() -> commandBuilder.bitopNot(destination, source));
    }

    @Override
    public Mono<Long> bitopOr(K destination, K... keys) {
        return createMono(() -> commandBuilder.bitopOr(destination, keys));
    }

    @Override
    public Mono<Long> bitopXor(K destination, K... keys) {
        return createMono(() -> commandBuilder.bitopXor(destination, keys));
    }

    @Override
    public Mono<Long> bitopDiff(K destination, K sourceKey, K... keys) {
        return createMono(() -> commandBuilder.bitopDiff(destination, sourceKey, keys));
    }

    @Override
    public Mono<Long> bitopDiff1(K destination, K sourceKey, K... keys) {
        return createMono(() -> commandBuilder.bitopDiff1(destination, sourceKey, keys));
    }

    @Override
    public Mono<Long> bitopAndor(K destination, K sourceKey, K... keys) {
        return createMono(() -> commandBuilder.bitopAndor(destination, sourceKey, keys));
    }

    @Override
    public Mono<Long> bitopOne(K destination, K... keys) {
        return createMono(() -> commandBuilder.bitopOne(destination, keys));
    }

    @Override
    public Mono<Long> bitpos(K key, boolean state) {
        return createMono(() -> commandBuilder.bitpos(key, state));
    }

    @Override
    public Mono<Long> bitpos(K key, boolean state, long start) {
        return createMono(() -> commandBuilder.bitpos(key, state, start));
    }

    @Override
    public Mono<Long> bitpos(K key, boolean state, long start, long end) {
        return createMono(() -> commandBuilder.bitpos(key, state, start, end));
    }

    @Override
    public Flux<Long> bitrangeintarray(K key, long start, long end) {
        return createDissolvingFlux(() -> commandBuilder.bitrangeintarray(key, start, end));
    }

    @Override
    public Flux<Long> bitrangeintarray(K key, long start, long end, BitRangeIntArrayArgs args) {
        return createDissolvingFlux(() -> commandBuilder.bitrangeintarray(key, start, end, args));
    }

    @Override
    public Mono<V> blmove(K source, K destination, LMoveArgs args, long timeout) {
        return createMono(() -> commandBuilder.blmove(source, destination, args, timeout));
    }

    @Override
    public Mono<V> blmove(K source, K destination, LMoveArgs args, double timeout) {
        return createMono(() -> commandBuilder.blmove(source, destination, args, timeout));
    }

    @Override
    public Flux<V> blmovem(K source, K destination, BLMovemArgs args) {
        return createDissolvingFlux(() -> commandBuilder.blmovem(source, destination, args));
    }

    @Override
    public Mono<KeyValue<K, List<V>>> blmpop(long timeout, LMPopArgs args, K... keys) {
        return createMono(() -> commandBuilder.blmpop(timeout, args, keys));
    }

    @Override
    public Mono<KeyValue<K, List<V>>> blmpop(double timeout, LMPopArgs args, K... keys) {
        return createMono(() -> commandBuilder.blmpop(timeout, args, keys));
    }

    @Override
    public Mono<KeyValue<K, V>> blpop(long timeout, K... keys) {
        return createMono(() -> commandBuilder.blpop(timeout, keys));
    }

    @Override
    public Mono<KeyValue<K, V>> blpop(double timeout, K... keys) {
        return createMono(() -> commandBuilder.blpop(timeout, keys));
    }

    @Override
    public Mono<KeyValue<K, V>> brpop(long timeout, K... keys) {
        return createMono(() -> commandBuilder.brpop(timeout, keys));
    }

    @Override
    public Mono<KeyValue<K, V>> brpop(double timeout, K... keys) {
        return createMono(() -> commandBuilder.brpop(timeout, keys));
    }

    @Deprecated
    @Override
    public Mono<V> brpoplpush(long timeout, K source, K destination) {
        return createMono(() -> commandBuilder.brpoplpush(timeout, source, destination));
    }

    @Deprecated
    @Override
    public Mono<V> brpoplpush(double timeout, K source, K destination) {
        return createMono(() -> commandBuilder.brpoplpush(timeout, source, destination));
    }

    @Override
    public Mono<String> clientCaching(boolean enabled) {
        return createMono(() -> commandBuilder.clientCaching(enabled));
    }

    @Override
    public Mono<K> clientGetname() {
        return createMono(commandBuilder::clientGetname);
    }

    @Override
    public Mono<Long> clientGetredir() {
        return createMono(commandBuilder::clientGetredir);
    }

    @Override
    public Mono<String> clientKill(String addr) {
        return createMono(() -> commandBuilder.clientKill(addr));
    }

    @Override
    public Mono<Long> clientKill(KillArgs killArgs) {
        return createMono(() -> commandBuilder.clientKill(killArgs));
    }

    @Override
    public Mono<String> clientList() {
        return createMono(commandBuilder::clientList);
    }

    @Override
    public Mono<String> clientList(ClientListArgs clientListArgs) {
        return createMono(() -> commandBuilder.clientList(clientListArgs));
    }

    @Override
    public Mono<String> clientInfo() {
        return createMono(commandBuilder::clientInfo);
    }

    @Override
    public Mono<String> clientNoEvict(boolean on) {
        return createMono(() -> commandBuilder.clientNoEvict(on));
    }

    @Override
    public Mono<String> clientNoTouch(boolean on) {
        return createMono(() -> commandBuilder.clientNoTouch(on));
    }

    @Override
    public Mono<Long> clientId() {
        return createMono(commandBuilder::clientId);
    }

    @Override
    public Mono<String> clientPause(long timeout) {
        return createMono(() -> commandBuilder.clientPause(timeout));
    }

    @Override
    public Mono<String> clientSetname(K name) {
        return createMono(() -> commandBuilder.clientSetname(name));
    }

    @Override
    public Mono<String> clientSetinfo(String key, String value) {
        return createMono(() -> commandBuilder.clientSetinfo(key, value));
    }

    @Override
    public Mono<String> clientTracking(TrackingArgs args) {
        return createMono(() -> commandBuilder.clientTracking(args));
    }

    @Override
    public Mono<TrackingInfo> clientTrackinginfo() {
        return createMono(commandBuilder::clientTrackinginfo);
    }

    @Override
    public Mono<Long> clientUnblock(long id, UnblockType type) {
        return createMono(() -> commandBuilder.clientUnblock(id, type));
    }

    @Override
    public Mono<String> clusterAddSlots(int... slots) {
        return createMono(() -> commandBuilder.clusterAddslots(slots));
    }

    @Override
    public Mono<String> clusterAddSlotsRange(Range<Integer>... ranges) {
        return createMono(() -> commandBuilder.clusterAddSlotsRange(ranges));
    }

    @Override
    public Mono<String> clusterBumpepoch() {
        return createMono(() -> commandBuilder.clusterBumpepoch());
    }

    @Override
    public Mono<Long> clusterCountFailureReports(String nodeId) {
        return createMono(() -> commandBuilder.clusterCountFailureReports(nodeId));
    }

    @Override
    public Mono<Long> clusterCountKeysInSlot(int slot) {
        return createMono(() -> commandBuilder.clusterCountKeysInSlot(slot));
    }

    @Override
    public Mono<String> clusterDelSlots(int... slots) {
        return createMono(() -> commandBuilder.clusterDelslots(slots));
    }

    @Override
    public Mono<String> clusterDelSlotsRange(Range<Integer>... ranges) {
        return createMono(() -> commandBuilder.clusterDelSlotsRange(ranges));
    }

    @Override
    public Mono<String> clusterFailover(boolean force) {
        return createMono(() -> commandBuilder.clusterFailover(force));
    }

    @Override
    public Mono<String> clusterFailover(boolean force, boolean takeOver) {
        return createMono(() -> commandBuilder.clusterFailover(force, takeOver));
    }

    @Override
    public Mono<String> clusterFlushslots() {
        return createMono(commandBuilder::clusterFlushslots);
    }

    @Override
    public Mono<String> clusterForget(String nodeId) {
        return createMono(() -> commandBuilder.clusterForget(nodeId));
    }

    @Override
    public Flux<K> clusterGetKeysInSlot(int slot, int count) {
        return createDissolvingFlux(() -> commandBuilder.clusterGetKeysInSlot(slot, count));
    }

    @Override
    public Mono<String> clusterInfo() {
        return createMono(commandBuilder::clusterInfo);
    }

    @Override
    public Mono<Long> clusterKeyslot(K key) {
        return createMono(() -> commandBuilder.clusterKeyslot(key));
    }

    @Override
    public Mono<String> clusterMeet(String ip, int port) {
        return createMono(() -> commandBuilder.clusterMeet(ip, port));
    }

    /**
     * Obtain the nodeId for the currently connected node.
     * <p>
     * This implementation first attempts to use the {@code CLUSTER MYID} command. If that command is not supported, it falls
     * back to parsing the {@code CLUSTER NODES} output to find the node marked with the {@code MYSELF} flag.
     *
     * @return Mono&lt;String&gt; simple-string-reply
     */
    @Override
    public Mono<String> clusterMyId() {
        return createMono(commandBuilder::clusterMyId)
                .onErrorResume(RedisCommandExecutionException.class, ex -> clusterMyIdFromClusterNodes())
                .filter(nodeId -> nodeId != null && !nodeId.isEmpty())
                .switchIfEmpty(Mono.defer(this::clusterMyIdFromClusterNodes));
    }

    /**
     * Extract the current node's ID by parsing {@code CLUSTER NODES} output.
     *
     * @return Mono containing the node ID if found, or error if no node has the MYSELF flag
     */
    private Mono<String> clusterMyIdFromClusterNodes() throws RedisException {
        return clusterNodes().map(nodes -> ClusterPartitionParser.parse(nodes).stream()
                .filter(node -> node.is(RedisClusterNode.NodeFlag.MYSELF)).findFirst().map(RedisClusterNode::getNodeId)
                .orElseThrow(() -> new RedisException("Failed to determine cluster node id")));
    }

    @Override
    public Mono<String> clusterMyShardId() {
        return createMono(commandBuilder::clusterMyShardId);
    }

    @Override
    public Mono<String> clusterNodes() {
        return createMono(commandBuilder::clusterNodes);
    }

    @Override
    public Mono<String> clusterReplicate(String nodeId) {
        return createMono(() -> commandBuilder.clusterReplicate(nodeId));
    }

    @Override
    public Flux<String> clusterReplicas(String nodeId) {
        return createDissolvingFlux(() -> commandBuilder.clusterReplicas(nodeId));
    }

    @Override
    public Mono<String> clusterReset(boolean hard) {
        return createMono(() -> commandBuilder.clusterReset(hard));
    }

    @Override
    public Mono<String> clusterSaveconfig() {
        return createMono(() -> commandBuilder.clusterSaveconfig());
    }

    @Override
    public Mono<String> clusterSetConfigEpoch(long configEpoch) {
        return createMono(() -> commandBuilder.clusterSetConfigEpoch(configEpoch));
    }

    @Override
    public Mono<String> clusterSetSlotImporting(int slot, String nodeId) {
        return createMono(() -> commandBuilder.clusterSetSlotImporting(slot, nodeId));
    }

    @Override
    public Mono<String> clusterSetSlotMigrating(int slot, String nodeId) {
        return createMono(() -> commandBuilder.clusterSetSlotMigrating(slot, nodeId));
    }

    @Override
    public Mono<String> clusterSetSlotNode(int slot, String nodeId) {
        return createMono(() -> commandBuilder.clusterSetSlotNode(slot, nodeId));
    }

    @Override
    public Mono<String> clusterSetSlotStable(int slot) {
        return createMono(() -> commandBuilder.clusterSetSlotStable(slot));
    }

    @Override
    public Mono<List<Object>> clusterShards() {
        return createMono(() -> commandBuilder.clusterShards());
    }

    @Override
    public Flux<String> clusterSlaves(String nodeId) {
        return createDissolvingFlux(() -> commandBuilder.clusterSlaves(nodeId));
    }

    @Override
    public Flux<Object> clusterSlots() {
        return createDissolvingFlux(commandBuilder::clusterSlots);
    }

    @Override
    public Flux<Object> command() {
        return createDissolvingFlux(commandBuilder::command);
    }

    @Override
    public Mono<Long> commandCount() {
        return createMono(commandBuilder::commandCount);
    }

    @Override
    public Flux<Object> commandInfo(String... commands) {
        return createDissolvingFlux(() -> commandBuilder.commandInfo(commands));
    }

    @Override
    public Flux<Object> commandInfo(CommandType... commands) {
        String[] stringCommands = new String[commands.length];
        for (int i = 0; i < commands.length; i++) {
            stringCommands[i] = commands[i].name();
        }

        return commandInfo(stringCommands);
    }

    @Override
    public Mono<Map<String, String>> configGet(String parameter) {
        return createMono(() -> commandBuilder.configGet(parameter));
    }

    @Override
    public Mono<Map<String, String>> configGet(String... parameters) {
        return createMono(() -> commandBuilder.configGet(parameters));
    }

    @Override
    public Mono<String> configResetstat() {
        return createMono(commandBuilder::configResetstat);
    }

    @Override
    public Mono<String> configRewrite() {
        return createMono(commandBuilder::configRewrite);
    }

    @Override
    public Mono<String> configSet(String parameter, String value) {
        return createMono(() -> commandBuilder.configSet(parameter, value));
    }

    @Override
    public Mono<String> configSet(Map<String, String> kvs) {
        return createMono(() -> commandBuilder.configSet(kvs));
    }

    @SuppressWarnings("unchecked")
    public <T, R> Flux<R> createDissolvingFlux(Supplier<RedisCommand<K, V, T>> commandSupplier) {
        return (Flux<R>) createFlux(commandSupplier, true);
    }

    public <T> Flux<T> createFlux(Supplier<RedisCommand<K, V, T>> commandSupplier) {
        return createFlux(commandSupplier, false);
    }

    private <T> Flux<T> createFlux(Supplier<RedisCommand<K, V, T>> commandSupplier, boolean dissolve) {

        if (tracingEnabled) {

            return withTraceContext().flatMapMany(it -> Flux
                    .from(new RedisPublisher<>(decorate(commandSupplier, it), connection, dissolve, getScheduler().next())));
        }

        return Flux.from(new RedisPublisher<>(commandSupplier, connection, dissolve, getScheduler().next()));
    }

    private Mono<TraceContext> withTraceContext() {

        return ReactorTraceContext.getContext()
                .switchIfEmpty(Mono.fromSupplier(() -> clientResources.tracing().initialTraceContextProvider()))
                .flatMap(p -> Mono
                        .deferContextual(ctx -> Mono.justOrEmpty(p.getTraceContextAsync(new ContextViewMapAdapter(ctx)).get())))
                .defaultIfEmpty(TraceContext.EMPTY);
    }

    /**
     * Helpers for propagating a {@link TraceContextProvider} through a Reactor {@link Context} on the reactive command path.
     *
     * @author Aleksandar Todorov
     * @since 7.8
     */
    public static final class ReactorTraceContext {

        private ReactorTraceContext() {
        }

        /**
         * Gets the {@link TraceContextProvider} from the Reactor {@link Context}.
         *
         * @return a {@link Mono} emitting the {@link TraceContextProvider} held in the subscriber {@link Context}, if any.
         */
        public static Mono<TraceContextProvider> getContext() {
            return Mono.deferContextual(Mono::justOrEmpty).filter(c -> c.hasKey(TraceContextProvider.class))
                    .map(c -> c.get(TraceContextProvider.class));
        }

        /**
         * Returns a {@link Function} that clears the {@link TraceContextProvider} from a Reactor {@link Context}.
         *
         * @return a {@link Function} that removes the {@link TraceContextProvider} from a {@link Context}.
         */
        public static Function<Context, Context> clearContext() {
            return context -> context.delete(TraceContextProvider.class);
        }

        /**
         * Creates a Reactor {@link Context} holding the given {@link TraceContextProvider} that can be merged into another
         * {@link Context}.
         *
         * @param provider the {@link TraceContextProvider} to place into the returned Reactor {@link Context}.
         * @return a Reactor {@link Context} containing the {@link TraceContextProvider}.
         */
        public static Context withTraceContextProvider(TraceContextProvider provider) {
            return Context.of(TraceContextProvider.class, provider);
        }

    }

    protected <T> Mono<T> createMono(CommandType type, CommandOutput<K, V, T> output, CommandArgs<K, V> args) {
        return createMono(() -> new Command<>(type, output, args));
    }

    public <T> Mono<T> createMono(Supplier<RedisCommand<K, V, T>> commandSupplier) {

        if (tracingEnabled) {

            return withTraceContext().flatMap(it -> Mono
                    .from(new RedisPublisher<>(decorate(commandSupplier, it), connection, false, getScheduler().next())));
        }

        return Mono.from(new RedisPublisher<>(commandSupplier, connection, false, getScheduler().next()));
    }

    private <T> Supplier<RedisCommand<K, V, T>> decorate(Supplier<RedisCommand<K, V, T>> commandSupplier,
            TraceContext traceContext) {
        return () -> new TracedCommand<>(commandSupplier.get(), traceContext);
    }

    @Override
    public Mono<Long> dbsize() {
        return createMono(commandBuilder::dbsize);
    }

    @Override
    public Mono<String> debugCrashAndRecover(Long delay) {
        return createMono(() -> (commandBuilder.debugCrashAndRecover(delay)));
    }

    @Override
    public Mono<String> debugHtstats(int db) {
        return createMono(() -> commandBuilder.debugHtstats(db));
    }

    @Override
    public Mono<String> debugObject(K key) {
        return createMono(() -> commandBuilder.debugObject(key));
    }

    @Override
    public Mono<Void> debugOom() {
        return createMono(commandBuilder::debugOom).then();
    }

    @Override
    public Mono<String> debugReload() {
        return createMono(() -> (commandBuilder.debugReload()));
    }

    @Override
    public Mono<String> debugRestart(Long delay) {
        return createMono(() -> (commandBuilder.debugRestart(delay)));
    }

    @Override
    public Mono<String> debugSdslen(K key) {
        return createMono(() -> (commandBuilder.debugSdslen(key)));
    }

    @Override
    public Mono<Void> debugSegfault() {
        return createFlux(commandBuilder::debugSegfault).then();
    }

    @Override
    public Mono<Long> decr(K key) {
        return createMono(() -> commandBuilder.decr(key));
    }

    @Override
    public Mono<Long> decrby(K key, long amount) {
        return createMono(() -> commandBuilder.decrby(key, amount));
    }

    @Override
    public Mono<Long> del(K... keys) {
        return createMono(() -> commandBuilder.del(keys));
    }

    public Mono<Long> del(Iterable<K> keys) {
        return createMono(() -> commandBuilder.del(keys));
    }

    @Override
    public Mono<Long> delex(K key, CompareCondition<V> condition) {
        return createMono(() -> commandBuilder.delex(key, condition));
    }

    @Override
    public String digest(String script) {
        return digest(encodeScript(script));
    }

    @Override
    public String digest(byte[] script) {
        return Base16.digest(script);
    }

    @Override
    public Mono<String> discard() {
        return createMono(commandBuilder::discard);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public <T> Flux<T> dispatch(ProtocolKeyword type, CommandOutput<K, V, ?> output) {

        LettuceAssert.notNull(type, "Command type must not be null");
        LettuceAssert.notNull(output, "CommandOutput type must not be null");

        return (Flux) createFlux(() -> new Command<>(type, output));
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    @Override
    public <T> Flux<T> dispatch(ProtocolKeyword type, CommandOutput<K, V, ?> output, CommandArgs<K, V> args) {

        LettuceAssert.notNull(type, "Command type must not be null");
        LettuceAssert.notNull(output, "CommandOutput type must not be null");
        LettuceAssert.notNull(args, "CommandArgs type must not be null");

        return (Flux) createFlux(() -> new Command<>(type, output, args));
    }

    @Override
    public Mono<byte[]> dump(K key) {
        return createMono(() -> commandBuilder.dump(key));
    }

    @Override
    public Mono<V> echo(V msg) {
        return createMono(() -> commandBuilder.echo(msg));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Flux<T> eval(String script, ScriptOutputType type, K... keys) {
        return eval(encodeScript(script), type, keys);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Flux<T> eval(byte[] script, ScriptOutputType type, K... keys) {
        return createFlux(() -> commandBuilder.eval(script, type, keys));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Flux<T> eval(String script, ScriptOutputType type, K[] keys, V... values) {
        return eval(encodeScript(script), type, keys, values);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Flux<T> eval(byte[] script, ScriptOutputType type, K[] keys, V... values) {
        return createFlux(() -> commandBuilder.eval(script, type, keys, values));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Flux<T> evalReadOnly(String script, ScriptOutputType type, K[] keys, V... values) {
        return evalReadOnly(encodeScript(script), type, keys, values);
    }

    @Override
    public <T> Flux<T> evalReadOnly(byte[] script, ScriptOutputType type, K[] keys, V... values) {
        return createFlux(() -> commandBuilder.eval(script, type, true, keys, values));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Flux<T> evalsha(String digest, ScriptOutputType type, K... keys) {
        return createFlux(() -> commandBuilder.evalsha(digest, type, keys));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Flux<T> evalsha(String digest, ScriptOutputType type, K[] keys, V... values) {
        return createFlux(() -> commandBuilder.evalsha(digest, type, keys, values));
    }

    @Override
    public <T> Flux<T> evalshaReadOnly(String digest, ScriptOutputType type, K[] keys, V... values) {
        return createFlux(() -> commandBuilder.evalsha(digest, type, true, keys, values));
    }

    @Override
    public Mono<TransactionResult> exec() {
        return createMono(EXEC, null, null);
    }

    public Mono<Boolean> exists(K key) {
        return createMono(() -> commandBuilder.exists(key));
    }

    @Override
    public Mono<Long> exists(K... keys) {
        return createMono(() -> commandBuilder.exists(keys));
    }

    public Mono<Long> exists(Iterable<K> keys) {
        return createMono(() -> commandBuilder.exists(keys));
    }

    @Override
    public Mono<Boolean> expire(K key, long seconds) {
        return expire(key, seconds, null);
    }

    @Override
    public Mono<Boolean> expire(K key, long seconds, ExpireArgs expireArgs) {
        return createMono(() -> commandBuilder.expire(key, seconds, expireArgs));
    }

    @Override
    public Mono<Boolean> expire(K key, Duration seconds) {
        return expire(key, seconds, null);
    }

    @Override
    public Mono<Boolean> expire(K key, Duration seconds, ExpireArgs expireArgs) {
        LettuceAssert.notNull(seconds, "Timeout must not be null");
        return expire(key, seconds.toMillis() / 1000, expireArgs);
    }

    @Override
    public Flux<Long> hexpire(K key, long seconds, K... fields) {
        return hexpire(key, seconds, null, fields);
    }

    @Override
    public Flux<Long> hexpire(K key, long seconds, ExpireArgs expireArgs, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hexpire(key, seconds, expireArgs, fields));
    }

    @Override
    public Flux<Long> hexpire(K key, Duration seconds, K... fields) {
        return hexpire(key, seconds, null, fields);
    }

    @Override
    public Flux<Long> hexpire(K key, Duration seconds, ExpireArgs expireArgs, K... fields) {
        LettuceAssert.notNull(seconds, "Timeout must not be null");
        return hexpire(key, seconds.toMillis() / 1000, expireArgs, fields);
    }

    @Override
    public Mono<Boolean> expireat(K key, long timestamp) {
        return expireat(key, timestamp, null);
    }

    @Override
    public Mono<Boolean> expireat(K key, long timestamp, ExpireArgs expireArgs) {
        return createMono(() -> commandBuilder.expireat(key, timestamp, expireArgs));
    }

    @Override
    public Mono<Boolean> expireat(K key, Date timestamp) {
        return expireat(key, timestamp, null);
    }

    @Override
    public Mono<Boolean> expireat(K key, Date timestamp, ExpireArgs expireArgs) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return expireat(key, timestamp.getTime() / 1000, expireArgs);
    }

    @Override
    public Mono<Boolean> expireat(K key, Instant timestamp) {
        return expireat(key, timestamp, null);
    }

    @Override
    public Mono<Boolean> expireat(K key, Instant timestamp, ExpireArgs expireArgs) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return expireat(key, timestamp.toEpochMilli() / 1000, expireArgs);
    }

    @Override
    public Flux<Long> hexpireat(K key, long timestamp, K... fields) {
        return hexpireat(key, timestamp, null, fields);
    }

    @Override
    public Flux<Long> hexpireat(K key, long timestamp, ExpireArgs expireArgs, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hexpireat(key, timestamp, expireArgs, fields));
    }

    @Override
    public Flux<Long> hexpireat(K key, Date timestamp, K... fields) {
        return hexpireat(key, timestamp, null, fields);
    }

    @Override
    public Flux<Long> hexpireat(K key, Date timestamp, ExpireArgs expireArgs, K... fields) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return hexpireat(key, timestamp.getTime() / 1000, expireArgs, fields);
    }

    @Override
    public Flux<Long> hexpireat(K key, Instant timestamp, K... fields) {
        return hexpireat(key, timestamp, null, fields);
    }

    @Override
    public Flux<Long> hexpireat(K key, Instant timestamp, ExpireArgs expireArgs, K... fields) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return hexpireat(key, timestamp.toEpochMilli() / 1000, expireArgs, fields);
    }

    @Override
    public Mono<Long> expiretime(K key) {
        return createMono(() -> commandBuilder.expiretime(key));
    }

    @Override
    public Flux<Long> hexpiretime(K key, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hexpiretime(key, fields));
    }

    @Override
    public Flux<Long> httl(K key, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.httl(key, fields));
    }

    @Override
    public Flux<Long> hpexpire(K key, long milliseconds, K... fields) {
        return hpexpire(key, milliseconds, null, fields);
    }

    @Override
    public Flux<Long> hpexpire(K key, long milliseconds, ExpireArgs expireArgs, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hpexpire(key, milliseconds, expireArgs, fields));
    }

    @Override
    public Flux<Long> hpexpire(K key, Duration milliseconds, K... fields) {
        return hpexpire(key, milliseconds, null, fields);
    }

    @Override
    public Flux<Long> hpexpire(K key, Duration milliseconds, ExpireArgs expireArgs, K... fields) {
        LettuceAssert.notNull(milliseconds, "Timeout must not be null");
        return hpexpire(key, milliseconds.toMillis(), expireArgs, fields);
    }

    @Override
    public Flux<Long> hpexpireat(K key, Date timestamp, K... fields) {
        return hpexpireat(key, timestamp, null, fields);
    }

    @Override
    public Flux<Long> hpexpireat(K key, Date timestamp, ExpireArgs expireArgs, K... fields) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return hpexpireat(key, timestamp.getTime(), expireArgs, fields);
    }

    @Override
    public Flux<Long> hpexpireat(K key, Instant timestamp, K... fields) {
        return hpexpireat(key, timestamp, null, fields);
    }

    @Override
    public Flux<Long> hpexpireat(K key, Instant timestamp, ExpireArgs expireArgs, K... fields) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return hpexpireat(key, timestamp.toEpochMilli(), expireArgs, fields);
    }

    @Override
    public Flux<Long> hpexpireat(K key, long timestamp, K... fields) {
        return hpexpireat(key, timestamp, null, fields);
    }

    @Override
    public Flux<Long> hpexpireat(K key, long timestamp, ExpireArgs expireArgs, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hpexpireat(key, timestamp, expireArgs, fields));
    }

    @Override
    public Flux<Long> hpexpiretime(K key, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hpexpiretime(key, fields));
    }

    @Override
    public Flux<Long> hpttl(K key, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hpttl(key, fields));
    }

    @Override
    public <T> Flux<T> fcall(String function, ScriptOutputType type, K... keys) {
        return createFlux(() -> commandBuilder.fcall(function, type, false, keys));
    }

    @Override
    public <T> Flux<T> fcall(String function, ScriptOutputType type, K[] keys, V... values) {
        return createFlux(() -> commandBuilder.fcall(function, type, false, keys, values));
    }

    @Override
    public <T> Flux<T> fcallReadOnly(String function, ScriptOutputType type, K... keys) {
        return createFlux(() -> commandBuilder.fcall(function, type, true, keys));
    }

    @Override
    public <T> Flux<T> fcallReadOnly(String function, ScriptOutputType type, K[] keys, V... values) {
        return createFlux(() -> commandBuilder.fcall(function, type, true, keys, values));
    }

    @Override
    public Mono<String> functionLoad(String functionCode) {
        return functionLoad(functionCode, false);
    }

    @Override
    public Mono<String> functionLoad(String functionCode, boolean replace) {
        return createMono(() -> commandBuilder.functionLoad(encodeScript(functionCode), replace));
    }

    @Override
    public Mono<byte[]> functionDump() {
        return createMono(commandBuilder::functionDump);
    }

    @Override
    public Mono<String> functionRestore(byte[] dump) {
        return createMono(() -> commandBuilder.functionRestore(dump, null));
    }

    @Override
    public Mono<String> functionRestore(byte[] dump, FunctionRestoreMode mode) {
        return createMono(() -> commandBuilder.functionRestore(dump, mode));
    }

    @Override
    public Mono<String> functionFlush(FlushMode flushMode) {
        return createMono(() -> commandBuilder.functionFlush(flushMode));
    }

    @Override
    public Mono<String> functionKill() {
        return createMono(commandBuilder::functionKill);
    }

    @Override
    public Flux<Map<String, Object>> functionList() {
        return createDissolvingFlux(() -> commandBuilder.functionList(null));
    }

    @Override
    public Flux<Map<String, Object>> functionList(String libraryName) {
        return createDissolvingFlux(() -> commandBuilder.functionList(libraryName));
    }

    @Override
    public Mono<String> flushall() {
        return createMono(commandBuilder::flushall);
    }

    @Override
    public Mono<String> flushall(FlushMode flushMode) {
        return createMono(() -> commandBuilder.flushall(flushMode));
    }

    @Override
    public Mono<String> flushallAsync() {
        return flushall(FlushMode.ASYNC);
    }

    @Override
    public Mono<String> flushdb() {
        return createMono(commandBuilder::flushdb);
    }

    @Override
    public Mono<String> flushdb(FlushMode flushMode) {
        return createMono(() -> commandBuilder.flushdb(flushMode));
    }

    @Override
    public Mono<String> flushdbAsync() {
        return flushdb(FlushMode.ASYNC);
    }

    @Override
    public Mono<String> hotkeysStart(HotkeysArgs args) {
        return createMono(() -> commandBuilder.hotkeysStart(args));
    }

    @Override
    public Mono<String> hotkeysStop() {
        return createMono(commandBuilder::hotkeysStop);
    }

    @Override
    public Mono<String> hotkeysReset() {
        return createMono(commandBuilder::hotkeysReset);
    }

    @Override
    public Mono<HotkeysReply> hotkeysGet() {
        return createMono(commandBuilder::hotkeysGet);
    }

    @Override
    public Mono<Long> geoadd(K key, double longitude, double latitude, V member) {
        return geoadd(key, longitude, latitude, member, null);
    }

    @Override
    public Mono<Long> geoadd(K key, double longitude, double latitude, V member, GeoAddArgs args) {
        return createMono(() -> commandBuilder.geoadd(key, longitude, latitude, member, args));
    }

    @Override
    public Mono<Long> geoadd(K key, Object... lngLatMember) {
        return createMono(() -> commandBuilder.geoadd(key, lngLatMember, null));
    }

    @Override
    public Mono<Long> geoadd(K key, GeoValue<V>... values) {
        return createMono(() -> commandBuilder.geoadd(key, values, null));
    }

    @Override
    public Mono<Long> geoadd(K key, GeoAddArgs args, Object... lngLatMember) {
        return createMono(() -> commandBuilder.geoadd(key, lngLatMember, args));
    }

    @Override
    public Mono<Long> geoadd(K key, GeoAddArgs args, GeoValue<V>... values) {
        return createMono(() -> commandBuilder.geoadd(key, values, args));
    }

    @Override
    public Mono<Double> geodist(K key, V from, V to, Unit unit) {
        return createMono(() -> commandBuilder.geodist(key, from, to, unit));
    }

    @Override
    public Flux<Value<String>> geohash(K key, V... members) {
        return createDissolvingFlux(() -> commandBuilder.geohash(key, members));
    }

    @Override
    public Flux<Value<GeoCoordinates>> geopos(K key, V... members) {
        return createDissolvingFlux(() -> commandBuilder.geoposValues(key, members));
    }

    @Deprecated
    @Override
    public Flux<V> georadius(K key, double longitude, double latitude, double distance, GeoArgs.Unit unit) {
        return georadius_ro(key, longitude, latitude, distance, unit);
    }

    @Deprecated
    @Override
    public Flux<GeoWithin<V>> georadius(K key, double longitude, double latitude, double distance, GeoArgs.Unit unit,
            GeoArgs geoArgs) {
        return georadius_ro(key, longitude, latitude, distance, unit, geoArgs);
    }

    @Deprecated
    @Override
    public Mono<Long> georadius(K key, double longitude, double latitude, double distance, Unit unit,
            GeoRadiusStoreArgs<K> geoRadiusStoreArgs) {
        return createMono(() -> commandBuilder.georadius(key, longitude, latitude, distance, unit.name(), geoRadiusStoreArgs));
    }

    protected Flux<V> georadius_ro(K key, double longitude, double latitude, double distance, Unit unit) {
        return createDissolvingFlux(
                () -> commandBuilder.georadius(GEORADIUS_RO, key, longitude, latitude, distance, unit.name()));
    }

    protected Flux<GeoWithin<V>> georadius_ro(K key, double longitude, double latitude, double distance, Unit unit,
            GeoArgs geoArgs) {
        return createDissolvingFlux(
                () -> commandBuilder.georadius(GEORADIUS_RO, key, longitude, latitude, distance, unit.name(), geoArgs));
    }

    @Deprecated
    @Override
    public Flux<V> georadiusbymember(K key, V member, double distance, GeoArgs.Unit unit) {
        return georadiusbymember_ro(key, member, distance, unit);
    }

    @Deprecated
    @Override
    public Flux<GeoWithin<V>> georadiusbymember(K key, V member, double distance, GeoArgs.Unit unit, GeoArgs geoArgs) {
        return georadiusbymember_ro(key, member, distance, unit, geoArgs);
    }

    @Deprecated
    @Override
    public Mono<Long> georadiusbymember(K key, V member, double distance, Unit unit, GeoRadiusStoreArgs<K> geoRadiusStoreArgs) {
        return createMono(() -> commandBuilder.georadiusbymember(key, member, distance, unit.name(), geoRadiusStoreArgs));
    }

    protected Flux<V> georadiusbymember_ro(K key, V member, double distance, Unit unit) {
        return createDissolvingFlux(
                () -> commandBuilder.georadiusbymember(GEORADIUSBYMEMBER_RO, key, member, distance, unit.name()));
    }

    protected Flux<GeoWithin<V>> georadiusbymember_ro(K key, V member, double distance, Unit unit, GeoArgs geoArgs) {
        return createDissolvingFlux(
                () -> commandBuilder.georadiusbymember(GEORADIUSBYMEMBER_RO, key, member, distance, unit.name(), geoArgs));
    }

    @Override
    public Flux<V> geosearch(K key, GeoSearch.GeoRef<K> reference, GeoSearch.GeoPredicate predicate) {
        return createDissolvingFlux(() -> commandBuilder.geosearch(key, reference, predicate));
    }

    @Override
    public Flux<GeoWithin<V>> geosearch(K key, GeoSearch.GeoRef<K> reference, GeoSearch.GeoPredicate predicate,
            GeoArgs geoArgs) {
        return createDissolvingFlux(() -> commandBuilder.geosearch(key, reference, predicate, geoArgs));
    }

    @Override
    public Mono<Long> geosearchstore(K destination, K key, GeoSearch.GeoRef<K> reference, GeoSearch.GeoPredicate predicate,
            GeoArgs geoArgs, boolean storeDist) {
        return createMono(() -> commandBuilder.geosearchstore(destination, key, reference, predicate, geoArgs, storeDist));
    }

    @Override
    public Mono<V> get(K key) {
        return createMono(() -> commandBuilder.get(key));
    }

    @Override
    public Mono<String> digestKey(K key) {
        return createMono(() -> commandBuilder.digestKey(key));
    }

    public StatefulConnection<K, V> getConnection() {
        return connection;
    }

    @Override
    public Mono<Long> getbit(K key, long offset) {
        return createMono(() -> commandBuilder.getbit(key, offset));
    }

    @Override
    public Mono<V> getdel(K key) {
        return createMono(() -> commandBuilder.getdel(key));
    }

    @Override
    public Mono<V> getex(K key, GetExArgs args) {
        return createMono(() -> commandBuilder.getex(key, args));
    }

    @Override
    public Mono<V> getrange(K key, long start, long end) {
        return createMono(() -> commandBuilder.getrange(key, start, end));
    }

    @Deprecated
    @Override
    public Mono<V> getset(K key, V value) {
        return createMono(() -> commandBuilder.getset(key, value));
    }

    @Override
    public Mono<Long> hdel(K key, K... fields) {
        return createMono(() -> commandBuilder.hdel(key, fields));
    }

    @Override
    public Mono<Boolean> hexists(K key, K field) {
        return createMono(() -> commandBuilder.hexists(key, field));
    }

    @Override
    public Mono<V> hget(K key, K field) {
        return createMono(() -> commandBuilder.hget(key, field));
    }

    @Override
    public Flux<KeyValue<K, V>> hgetall(K key) {
        return createDissolvingFlux(() -> commandBuilder.hgetallKeyValue(key));
    }

    @Override
    public Mono<Long> hgetall(KeyValueStreamingChannel<K, V> channel, K key) {
        return createMono(() -> commandBuilder.hgetall(channel, key));
    }

    @Override
    public Mono<Long> hincrby(K key, K field, long amount) {
        return createMono(() -> commandBuilder.hincrby(key, field, amount));
    }

    @Override
    public Mono<Double> hincrbyfloat(K key, K field, double amount) {
        return createMono(() -> commandBuilder.hincrbyfloat(key, field, amount));
    }

    @Override
    public Flux<K> hkeys(K key) {
        return createDissolvingFlux(() -> commandBuilder.hkeys(key));
    }

    @Override
    public Mono<Long> hkeys(KeyStreamingChannel<K> channel, K key) {
        return createMono(() -> commandBuilder.hkeys(channel, key));
    }

    @Override
    public Mono<Long> hlen(K key) {
        return createMono(() -> commandBuilder.hlen(key));
    }

    @Override
    public Flux<KeyValue<K, V>> hmget(K key, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hmgetKeyValue(key, fields));
    }

    @Override
    public Mono<Long> hmget(KeyValueStreamingChannel<K, V> channel, K key, K... fields) {
        return createMono(() -> commandBuilder.hmget(channel, key, fields));
    }

    @Override
    public Mono<K> hrandfield(K key) {
        return createMono(() -> commandBuilder.hrandfield(key));
    }

    @Override
    public Flux<K> hrandfield(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.hrandfield(key, count));
    }

    @Override
    public Mono<KeyValue<K, V>> hrandfieldWithvalues(K key) {
        return createMono(() -> commandBuilder.hrandfieldWithvalues(key));
    }

    @Override
    public Flux<KeyValue<K, V>> hrandfieldWithvalues(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.hrandfieldWithvalues(key, count));
    }

    @Override
    @Deprecated
    public Mono<String> hmset(K key, Map<K, V> map) {
        return createMono(() -> commandBuilder.hmset(key, map));
    }

    @Override
    public Mono<MapScanCursor<K, V>> hscan(K key) {
        return createMono(() -> commandBuilder.hscan(key));
    }

    @Override
    public Mono<KeyScanCursor<K>> hscanNovalues(K key) {
        return createMono(() -> commandBuilder.hscanNovalues(key));
    }

    @Override
    public Mono<MapScanCursor<K, V>> hscan(K key, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.hscan(key, scanArgs));
    }

    @Override
    public Mono<KeyScanCursor<K>> hscanNovalues(K key, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.hscanNovalues(key, scanArgs));
    }

    @Override
    public Mono<MapScanCursor<K, V>> hscan(K key, ScanCursor scanCursor, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.hscan(key, scanCursor, scanArgs));
    }

    @Override
    public Mono<KeyScanCursor<K>> hscanNovalues(K key, ScanCursor scanCursor, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.hscanNovalues(key, scanCursor, scanArgs));
    }

    @Override
    public Mono<MapScanCursor<K, V>> hscan(K key, ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.hscan(key, scanCursor));
    }

    @Override
    public Mono<KeyScanCursor<K>> hscanNovalues(K key, ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.hscanNovalues(key, scanCursor));
    }

    @Override
    public Mono<StreamScanCursor> hscan(KeyValueStreamingChannel<K, V> channel, K key) {
        return createMono(() -> commandBuilder.hscanStreaming(channel, key));
    }

    @Override
    public Mono<StreamScanCursor> hscanNovalues(KeyStreamingChannel<K> channel, K key) {
        return createMono(() -> commandBuilder.hscanNoValuesStreaming(channel, key));
    }

    @Override
    public Mono<StreamScanCursor> hscan(KeyValueStreamingChannel<K, V> channel, K key, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.hscanStreaming(channel, key, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> hscanNovalues(KeyStreamingChannel<K> channel, K key, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.hscanNoValuesStreaming(channel, key, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> hscan(KeyValueStreamingChannel<K, V> channel, K key, ScanCursor scanCursor,
            ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.hscanStreaming(channel, key, scanCursor, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> hscanNovalues(KeyStreamingChannel<K> channel, K key, ScanCursor scanCursor,
            ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.hscanNoValuesStreaming(channel, key, scanCursor, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> hscan(KeyValueStreamingChannel<K, V> channel, K key, ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.hscanStreaming(channel, key, scanCursor));
    }

    @Override
    public Mono<StreamScanCursor> hscanNovalues(KeyStreamingChannel<K> channel, K key, ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.hscanNoValuesStreaming(channel, key, scanCursor));
    }

    @Override
    public Mono<Boolean> hset(K key, K field, V value) {
        return createMono(() -> commandBuilder.hset(key, field, value));
    }

    @Override
    public Mono<Long> hset(K key, Map<K, V> map) {
        return createMono(() -> commandBuilder.hset(key, map));
    }

    @Override
    public Mono<String> himportSet(K key, HashImport<K> fieldset, V... values) {

        return Mono.defer(() -> {

            HashImportSetCommand<K, V> set;
            try {
                set = commandBuilder.himportSet(key, fieldset, values);
            } catch (RuntimeException e) {
                return Mono.error(e);
            }

            if (!fieldset.retain()) {
                return Mono.error(new IllegalStateException("HashImport has been discarded and must not be reused"));
            }

            return createMono(() -> set).doFinally(signal -> fieldset.release());
        });
    }

    @Override
    public Mono<Long> hsetex(K key, Map<K, V> map) {
        return createMono(() -> commandBuilder.hsetex(key, map));
    }

    @Override
    public Mono<Long> hsetex(K key, HSetExArgs hSetExArgs, Map<K, V> map) {
        return createMono(() -> commandBuilder.hsetex(key, hSetExArgs, map));
    }

    @Override
    public Flux<KeyValue<K, V>> hgetex(K key, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hgetex(key, fields));
    }

    @Override
    public Flux<KeyValue<K, V>> hgetex(K key, HGetExArgs hGetExArgs, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hgetex(key, hGetExArgs, fields));
    }

    @Override
    public Mono<Long> hgetex(KeyValueStreamingChannel<K, V> channel, K key, HGetExArgs hGetExArgs, K... fields) {
        return createMono(() -> commandBuilder.hgetex(channel, key, hGetExArgs, fields));
    }

    @Override
    public Flux<KeyValue<K, V>> hgetdel(K key, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hgetdel(key, fields));
    }

    @Override
    public Mono<Long> hgetdel(KeyValueStreamingChannel<K, V> channel, K key, K... fields) {
        return createMono(() -> commandBuilder.hgetdel(channel, key, fields));
    }

    @Override
    public Mono<Boolean> hsetnx(K key, K field, V value) {
        return createMono(() -> commandBuilder.hsetnx(key, field, value));
    }

    @Override
    public Mono<Long> hstrlen(K key, K field) {
        return createMono(() -> commandBuilder.hstrlen(key, field));
    }

    @Override
    public Flux<V> hvals(K key) {
        return createDissolvingFlux(() -> commandBuilder.hvals(key));
    }

    @Override
    public Mono<Long> hvals(ValueStreamingChannel<V> channel, K key) {
        return createMono(() -> commandBuilder.hvals(channel, key));
    }

    @Override
    public Mono<Long> incr(K key) {
        return createMono(() -> commandBuilder.incr(key));
    }

    @Override
    public Mono<Long> incrby(K key, long amount) {
        return createMono(() -> commandBuilder.incrby(key, amount));
    }

    @Override
    public Mono<Double> incrbyfloat(K key, double amount) {
        return createMono(() -> commandBuilder.incrbyfloat(key, amount));
    }

    @Override
    public Mono<IncrexValue<Long>> increx(K key) {
        return createMono(() -> commandBuilder.increx(key));
    }

    @Override
    public Mono<IncrexValue<Long>> increx(K key, long amount, IncrexArgs increxArgs) {
        return createMono(() -> commandBuilder.increx(key, amount, increxArgs));
    }

    @Override
    public Mono<IncrexValue<Double>> increx(K key, double amount, IncrexFloatArgs increxArgs) {
        return createMono(() -> commandBuilder.increx(key, amount, increxArgs));
    }

    @Override
    public Mono<String> info() {
        return createMono(commandBuilder::info);
    }

    @Override
    public Mono<String> info(String section) {
        return createMono(() -> commandBuilder.info(section));
    }

    @Override
    public Mono<String> ftCreate(String index, CreateArgs options, List<FieldArgs> fieldArgs) {
        return createMono(() -> searchCommandBuilder.ftCreate(index, options, fieldArgs));
    }

    @Override
    public Mono<String> ftCreate(String index, List<FieldArgs> fieldArgs) {
        return createMono(() -> searchCommandBuilder.ftCreate(index, null, fieldArgs));
    }

    @Override
    public Mono<String> ftAliasadd(String alias, String index) {
        return createMono(() -> searchCommandBuilder.ftAliasadd(alias, index));
    }

    @Override
    public Mono<String> ftAliasupdate(String alias, String index) {
        return createMono(() -> searchCommandBuilder.ftAliasupdate(alias, index));
    }

    @Override
    public Mono<String> ftAliasdel(String alias) {
        return createMono(() -> searchCommandBuilder.ftAliasdel(alias));
    }

    @Override
    public Flux<String> ftAliaslist(String index) {
        return createDissolvingFlux(() -> searchCommandBuilder.ftAliaslist(index));
    }

    @Override
    public Mono<String> ftAlter(String index, boolean skipInitialScan, List<FieldArgs> fieldArgs) {
        return createMono(() -> searchCommandBuilder.ftAlter(index, skipInitialScan, fieldArgs));
    }

    @Override
    public Flux<String> ftTagvals(String index, String fieldName) {
        return createDissolvingFlux(() -> searchCommandBuilder.ftTagvals(index, fieldName));
    }

    @Override
    public Mono<SpellCheckResult> ftSpellcheck(String index, String query) {
        return createMono(() -> searchCommandBuilder.ftSpellcheck(index, query));
    }

    @Override
    public Mono<SpellCheckResult> ftSpellcheck(String index, String query, SpellCheckArgs args) {
        return createMono(() -> searchCommandBuilder.ftSpellcheck(index, query, args));
    }

    @Override
    public Mono<Long> ftDictadd(String dict, String... terms) {
        return createMono(() -> searchCommandBuilder.ftDictadd(dict, terms));
    }

    @Override
    public Mono<Long> ftDictdel(String dict, String... terms) {
        return createMono(() -> searchCommandBuilder.ftDictdel(dict, terms));
    }

    @Override
    public Flux<String> ftDictdump(String dict) {
        return createDissolvingFlux(() -> searchCommandBuilder.ftDictdump(dict));
    }

    @Override
    public Mono<String> ftExplain(String index, String query) {
        return createMono(() -> searchCommandBuilder.ftExplain(index, query));
    }

    @Override
    public Mono<String> ftExplain(String index, String query, ExplainArgs args) {
        return createMono(() -> searchCommandBuilder.ftExplain(index, query, args));
    }

    @Override
    public Flux<String> ftList() {
        return createDissolvingFlux(() -> searchCommandBuilder.ftList());
    }

    @Override
    public Mono<Map<String, List<String>>> ftSyndump(String index) {
        return createMono(() -> searchCommandBuilder.ftSyndump(index));
    }

    @Override
    public Mono<String> ftSynupdate(String index, String synonymGroupId, String... terms) {
        return createMono(() -> searchCommandBuilder.ftSynupdate(index, synonymGroupId, terms));
    }

    @Override
    public Mono<String> ftSynupdate(String index, String synonymGroupId, SynUpdateArgs args, String... terms) {
        return createMono(() -> searchCommandBuilder.ftSynupdate(index, synonymGroupId, args, terms));
    }

    @Override
    public Mono<Long> ftSugadd(K key, String suggestion, double score) {
        return createMono(() -> searchCommandBuilder.ftSugadd(key, suggestion, score));
    }

    @Override
    public Mono<Long> ftSugadd(K key, String suggestion, double score, SugAddArgs args) {
        return createMono(() -> searchCommandBuilder.ftSugadd(key, suggestion, score, args));
    }

    @Override
    public Mono<Boolean> ftSugdel(K key, String suggestion) {
        return createMono(() -> searchCommandBuilder.ftSugdel(key, suggestion));
    }

    @Override
    public Flux<Suggestion> ftSugget(K key, String prefix) {
        return createDissolvingFlux(() -> searchCommandBuilder.ftSugget(key, prefix));
    }

    @Override
    public Flux<Suggestion> ftSugget(K key, String prefix, SugGetArgs args) {
        return createDissolvingFlux(() -> searchCommandBuilder.ftSugget(key, prefix, args));
    }

    @Override
    public Mono<Long> ftSuglen(K key) {
        return createMono(() -> searchCommandBuilder.ftSuglen(key));
    }

    @Override
    public Mono<String> ftAlter(String index, List<FieldArgs> fieldArgs) {
        return createMono(() -> searchCommandBuilder.ftAlter(index, false, fieldArgs));
    }

    @Override
    public Mono<String> ftCursordel(String index, Cursor cursor) {
        return createMono(() -> {
            if (cursor == null) {
                throw new IllegalArgumentException("cursor must not be null");
            }
            long cursorId = cursor.getCursorId();
            return searchCommandBuilder.ftCursordel(index, cursorId > 0 ? cursorId : 0);
        });
    }

    @Override
    public Mono<String> ftDropindex(String index, boolean deleteDocumentKeys) {
        return createMono(() -> searchCommandBuilder.ftDropindex(index, deleteDocumentKeys));
    }

    @Override
    public Mono<String> ftDropindex(String index) {
        return createMono(() -> searchCommandBuilder.ftDropindex(index, false));
    }

    @Override
    public Mono<SearchReply<K>> ftSearch(String index, String query, SearchArgs<K> args) {
        return createMono(() -> searchCommandBuilder.ftSearch(index, query, args));
    }

    @Override
    public Mono<SearchReply<K>> ftSearch(String index, String query) {
        return createMono(() -> searchCommandBuilder.ftSearch(index, query, SearchArgs.<K> builder().build()));
    }

    @Override
    public Mono<HybridReply<K>> ftHybrid(String index, HybridArgs args) {
        return createMono(() -> searchCommandBuilder.ftHybrid(index, args));
    }

    @Override
    public Mono<AggregationReply<K>> ftAggregate(String index, String query, AggregateArgs args) {
        return createMono(() -> searchCommandBuilder.ftAggregate(index, query, args));
    }

    @Override
    public Mono<AggregationReply<K>> ftAggregate(String index, String query) {
        return createMono(() -> searchCommandBuilder.ftAggregate(index, query, null));
    }

    @Override
    public Mono<AggregationReply<K>> ftCursorread(String index, Cursor cursor, int count) {
        return createMono(() -> {
            if (cursor == null) {
                throw new IllegalArgumentException("cursor must not be null");
            }
            long cursorId = cursor.getCursorId();
            return searchCommandBuilder.ftCursorread(index, cursorId > 0 ? cursorId : 0, count);
        });
    }

    @Override
    public Mono<AggregationReply<K>> ftCursorread(String index, Cursor cursor) {
        return ftCursorread(index, cursor, -1);
    }

    @Override
    public Flux<Long> jsonArrappend(K key, JsonPath jsonPath, JsonValue... values) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrappend(key, jsonPath, values));
    }

    @Override
    public Flux<Long> jsonArrappend(K key, JsonValue... values) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrappend(key, JsonPath.ROOT_PATH, values));
    }

    @Override
    public Flux<Long> jsonArrappend(K key, JsonPath jsonPath, String... jsonStrings) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrappend(key, jsonPath, jsonStrings));
    }

    @Override
    public Flux<Long> jsonArrappend(K key, String... jsonStrings) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrappend(key, JsonPath.ROOT_PATH, jsonStrings));
    }

    @Override
    public Flux<Long> jsonArrindex(K key, JsonPath jsonPath, JsonValue value, JsonRangeArgs range) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrindex(key, jsonPath, value, range));
    }

    @Override
    public Flux<Long> jsonArrindex(K key, JsonPath jsonPath, JsonValue value) {
        final JsonRangeArgs args = JsonRangeArgs.Builder.defaults();
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrindex(key, jsonPath, value, args));
    }

    @Override
    public Flux<Long> jsonArrindex(K key, JsonPath jsonPath, String jsonString, JsonRangeArgs range) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrindex(key, jsonPath, jsonString, range));
    }

    @Override
    public Flux<Long> jsonArrindex(K key, JsonPath jsonPath, String jsonString) {
        return createDissolvingFlux(
                () -> jsonCommandBuilder.jsonArrindex(key, jsonPath, jsonString, JsonRangeArgs.Builder.defaults()));
    }

    @Override
    public Flux<Long> jsonArrinsert(K key, JsonPath jsonPath, int index, JsonValue... values) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrinsert(key, jsonPath, index, values));
    }

    @Override
    public Flux<Long> jsonArrinsert(K key, JsonPath jsonPath, int index, String... jsonStrings) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrinsert(key, jsonPath, index, jsonStrings));
    }

    @Override
    public Flux<Long> jsonArrlen(K key, JsonPath jsonPath) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrlen(key, jsonPath));
    }

    @Override
    public Flux<Long> jsonArrlen(K key) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrlen(key, JsonPath.ROOT_PATH));
    }

    @Override
    public Flux<JsonValue> jsonArrpop(K key, JsonPath jsonPath, int index) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrpop(key, jsonPath, index));
    }

    @Override
    public Flux<JsonValue> jsonArrpop(K key, JsonPath jsonPath) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrpop(key, jsonPath, -1));
    }

    @Override
    public Flux<JsonValue> jsonArrpop(K key) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrpop(key, JsonPath.ROOT_PATH, -1));
    }

    @Override
    public Flux<String> jsonArrpopRaw(K key, JsonPath jsonPath, int index) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrpopRaw(key, jsonPath, index));
    }

    @Override
    public Flux<String> jsonArrpopRaw(K key, JsonPath jsonPath) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrpopRaw(key, jsonPath, -1));
    }

    @Override
    public Flux<String> jsonArrpopRaw(K key) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrpopRaw(key, JsonPath.ROOT_PATH, -1));
    }

    @Override
    public Flux<Long> jsonArrtrim(K key, JsonPath jsonPath, int start, int stop) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrtrim(key, jsonPath, start, stop));
    }

    @Override
    public Flux<Long> jsonArrtrim(K key, JsonPath jsonPath, JsonRangeArgs range) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonArrtrim(key, jsonPath, range));
    }

    @Override
    public Mono<Long> jsonClear(K key, JsonPath jsonPath) {
        return createMono(() -> jsonCommandBuilder.jsonClear(key, jsonPath));
    }

    @Override
    public Mono<Long> jsonClear(K key) {
        return createMono(() -> jsonCommandBuilder.jsonClear(key, JsonPath.ROOT_PATH));
    }

    @Override
    public Mono<Long> jsonDel(K key, JsonPath jsonPath) {
        return createMono(() -> jsonCommandBuilder.jsonDel(key, jsonPath));
    }

    @Override
    public Flux<String> jsonGetRaw(K key, JsonGetArgs options, JsonPath... jsonPaths) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonGetRaw(key, options, jsonPaths));
    }

    @Override
    public Flux<String> jsonGetRaw(K key, JsonPath... jsonPaths) {
        final JsonGetArgs args = JsonGetArgs.Builder.defaults();
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonGetRaw(key, args, jsonPaths));
    }

    @Override
    public Mono<Long> jsonDel(K key) {
        return createMono(() -> jsonCommandBuilder.jsonDel(key, JsonPath.ROOT_PATH));
    }

    @Override
    public Flux<JsonValue> jsonGet(K key, JsonGetArgs options, JsonPath... jsonPaths) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonGet(key, options, jsonPaths));
    }

    @Override
    public Flux<JsonValue> jsonGet(K key, JsonPath... jsonPaths) {
        final JsonGetArgs args = JsonGetArgs.Builder.defaults();
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonGet(key, args, jsonPaths));
    }

    @Override
    public Mono<String> jsonMerge(K key, JsonPath jsonPath, JsonValue value) {
        return createMono(() -> jsonCommandBuilder.jsonMerge(key, jsonPath, value));
    }

    @Override
    public Mono<String> jsonMerge(K key, JsonPath jsonPath, String jsonString) {
        return createMono(() -> jsonCommandBuilder.jsonMerge(key, jsonPath, jsonString));
    }

    @Override
    public Flux<JsonValue> jsonMGet(JsonPath jsonPath, K... keys) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonMGet(jsonPath, keys));
    }

    @Override
    public Mono<String> jsonMSet(List<JsonMsetArgs<K, V>> arguments) {
        return createMono(() -> jsonCommandBuilder.jsonMSet(arguments));
    }

    @Override
    public Flux<String> jsonMGetRaw(JsonPath jsonPath, K... keys) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonMGetRaw(jsonPath, keys));
    }

    @Override
    public Flux<Number> jsonNumincrby(K key, JsonPath jsonPath, Number number) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonNumincrby(key, jsonPath, number));
    }

    @Override
    public Flux<V> jsonObjkeys(K key, JsonPath jsonPath) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonObjkeys(key, jsonPath));
    }

    @Override
    public Flux<V> jsonObjkeys(K key) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonObjkeys(key, JsonPath.ROOT_PATH));
    }

    @Override
    public Flux<Long> jsonObjlen(K key, JsonPath jsonPath) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonObjlen(key, jsonPath));
    }

    @Override
    public Flux<Long> jsonObjlen(K key) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonObjlen(key, JsonPath.ROOT_PATH));
    }

    @Override
    public Mono<String> jsonSet(K key, JsonPath jsonPath, JsonValue value, JsonSetArgs options) {
        return createMono(() -> jsonCommandBuilder.jsonSet(key, jsonPath, value, options));
    }

    @Override
    public Mono<String> jsonSet(K key, JsonPath jsonPath, JsonValue value) {
        final JsonSetArgs args = JsonSetArgs.Builder.defaults();
        return createMono(() -> jsonCommandBuilder.jsonSet(key, jsonPath, value, args));
    }

    @Override
    public Mono<String> jsonSet(K key, JsonPath jsonPath, String jsonString, JsonSetArgs options) {
        return createMono(() -> jsonCommandBuilder.jsonSet(key, jsonPath, jsonString, options));
    }

    @Override
    public Mono<String> jsonSet(K key, JsonPath jsonPath, String jsonString) {
        return createMono(() -> jsonCommandBuilder.jsonSet(key, jsonPath, jsonString, JsonSetArgs.Builder.defaults()));
    }

    @Override
    public Flux<Long> jsonStrappend(K key, JsonPath jsonPath, JsonValue value) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonStrappend(key, jsonPath, value));
    }

    @Override
    public Flux<Long> jsonStrappend(K key, JsonValue value) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonStrappend(key, JsonPath.ROOT_PATH, value));
    }

    @Override
    public Flux<Long> jsonStrappend(K key, JsonPath jsonPath, String jsonString) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonStrappend(key, jsonPath, jsonString));
    }

    @Override
    public Flux<Long> jsonStrappend(K key, String jsonString) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonStrappend(key, JsonPath.ROOT_PATH, jsonString));
    }

    @Override
    public Flux<Long> jsonStrlen(K key, JsonPath jsonPath) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonStrlen(key, jsonPath));
    }

    @Override
    public Flux<Long> jsonStrlen(K key) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonStrlen(key, JsonPath.ROOT_PATH));
    }

    @Override
    public Flux<Long> jsonToggle(K key, JsonPath jsonPath) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonToggle(key, jsonPath));
    }

    @Override
    public Flux<JsonType> jsonType(K key, JsonPath jsonPath) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonType(key, jsonPath));
    }

    @Override
    public Flux<JsonType> jsonType(K key) {
        return createDissolvingFlux(() -> jsonCommandBuilder.jsonType(key, JsonPath.ROOT_PATH));
    }

    @Override
    public Mono<Boolean> vadd(K key, V element, Double... vectors) {
        return createMono(() -> vectorSetCommandBuilder.vadd(key, element, null, vectors));
    }

    @Override
    public Mono<Boolean> vadd(K key, int dimensionality, V element, Double... vectors) {
        return createMono(() -> vectorSetCommandBuilder.vadd(key, dimensionality, element, null, vectors));
    }

    @Override
    public Mono<Boolean> vadd(K key, V element, VAddArgs args, Double... vectors) {
        return createMono(() -> vectorSetCommandBuilder.vadd(key, element, args, vectors));
    }

    @Override
    public Mono<Boolean> vadd(K key, int dimensionality, V element, VAddArgs args, Double... vectors) {
        return createMono(() -> vectorSetCommandBuilder.vadd(key, dimensionality, element, args, vectors));
    }

    @Override
    public Mono<Long> vcard(K key) {
        return createMono(() -> vectorSetCommandBuilder.vcard(key));
    }

    @Override
    public Mono<Boolean> vismember(K key, V element) {
        return createMono(() -> vectorSetCommandBuilder.vismember(key, element));
    }

    @Override
    public Mono<Boolean> vClearAttributes(K key, V element) {
        return createMono(() -> vectorSetCommandBuilder.vsetattr(key, element, ""));
    }

    @Override
    public Mono<Long> vdim(K key) {
        return createMono(() -> vectorSetCommandBuilder.vdim(key));
    }

    @Override
    public Flux<Double> vemb(K key, V element) {
        return createDissolvingFlux(() -> vectorSetCommandBuilder.vemb(key, element));
    }

    @Override
    public Mono<RawVector> vembRaw(K key, V element) {
        return createMono(() -> vectorSetCommandBuilder.vembRaw(key, element));
    }

    @Override
    public Mono<String> vgetattr(K key, V element) {
        return createMono(() -> vectorSetCommandBuilder.vgetattr(key, element));
    }

    @Override
    public Flux<JsonValue> vgetattrAsJsonValue(K key, V element) {
        return createDissolvingFlux(() -> vectorSetCommandBuilder.vgetattrAsJsonValue(key, element));
    }

    @Override
    public Mono<VectorMetadata> vinfo(K key) {
        return createMono(() -> vectorSetCommandBuilder.vinfo(key));
    }

    @Override
    public Flux<V> vlinks(K key, V element) {
        return createDissolvingFlux(() -> vectorSetCommandBuilder.vlinks(key, element));
    }

    @Override
    public Mono<Map<V, Double>> vlinksWithScores(K key, V element) {
        return createMono(() -> vectorSetCommandBuilder.vlinksWithScores(key, element));
    }

    @Override
    public Mono<V> vrandmember(K key) {
        return createMono(() -> vectorSetCommandBuilder.vrandmember(key));
    }

    @Override
    public Flux<V> vrandmember(K key, int count) {
        return createDissolvingFlux(() -> vectorSetCommandBuilder.vrandmember(key, count));
    }

    @Override
    public Mono<Boolean> vrem(K key, V element) {
        return createMono(() -> vectorSetCommandBuilder.vrem(key, element));
    }

    @Override
    public Mono<Boolean> vsetattr(K key, V element, String json) {
        return createMono(() -> vectorSetCommandBuilder.vsetattr(key, element, json));
    }

    @Override
    public Mono<Boolean> vsetattr(K key, V element, JsonValue json) {
        return createMono(() -> vectorSetCommandBuilder.vsetattr(key, element, json));
    }

    @Override
    public Flux<V> vsim(K key, Double... vectors) {
        return createDissolvingFlux(() -> vectorSetCommandBuilder.vsim(key, null, vectors));
    }

    @Override
    public Flux<V> vsim(K key, V element) {
        return createDissolvingFlux(() -> vectorSetCommandBuilder.vsim(key, null, element));
    }

    @Override
    public Flux<V> vsim(K key, VSimArgs args, Double... vectors) {
        return createDissolvingFlux(() -> vectorSetCommandBuilder.vsim(key, args, vectors));
    }

    @Override
    public Flux<V> vsim(K key, VSimArgs args, V element) {
        return createDissolvingFlux(() -> vectorSetCommandBuilder.vsim(key, args, element));
    }

    @Override
    public Mono<Map<V, Double>> vsimWithScore(K key, Double... vectors) {
        return createMono(() -> vectorSetCommandBuilder.vsimWithScore(key, null, vectors));
    }

    @Override
    public Mono<Map<V, Double>> vsimWithScore(K key, V element) {
        return createMono(() -> vectorSetCommandBuilder.vsimWithScore(key, null, element));
    }

    @Override
    public Mono<Map<V, Double>> vsimWithScore(K key, VSimArgs args, Double... vectors) {
        return createMono(() -> vectorSetCommandBuilder.vsimWithScore(key, args, vectors));
    }

    @Override
    public Mono<Map<V, Double>> vsimWithScore(K key, VSimArgs args, V element) {
        return createMono(() -> vectorSetCommandBuilder.vsimWithScore(key, args, element));
    }

    @Override
    public Mono<Map<V, VSimScoreAttribs>> vsimWithScoreWithAttribs(K key, Double... vectors) {
        return createMono(() -> vectorSetCommandBuilder.vsimWithScoreWithAttribs(key, null, vectors));
    }

    @Override
    public Mono<Map<V, VSimScoreAttribs>> vsimWithScoreWithAttribs(K key, V element) {
        return createMono(() -> vectorSetCommandBuilder.vsimWithScoreWithAttribs(key, null, element));
    }

    @Override
    public Mono<Map<V, VSimScoreAttribs>> vsimWithScoreWithAttribs(K key, VSimArgs args, Double... vectors) {
        return createMono(() -> vectorSetCommandBuilder.vsimWithScoreWithAttribs(key, args, vectors));
    }

    @Override
    public Mono<Map<V, VSimScoreAttribs>> vsimWithScoreWithAttribs(K key, VSimArgs args, V element) {
        return createMono(() -> vectorSetCommandBuilder.vsimWithScoreWithAttribs(key, args, element));
    }

    @Override
    public Flux<K> keys(String pattern) {
        return createDissolvingFlux(() -> commandBuilder.keys(pattern));
    }

    /**
     * Find all keys matching the given pattern (legacy overload).
     *
     * @param pattern the pattern type: patternkey (pattern).
     * @return K array-reply list of keys matching {@code pattern}.
     * @deprecated Use {@link #keys(String)} instead. This legacy overload will be removed in a later version.
     */
    @Deprecated
    @Override
    public Flux<K> keysLegacy(K pattern) {
        return createDissolvingFlux(() -> commandBuilder.keysLegacy(pattern));
    }

    @Override
    public Mono<Long> keys(KeyStreamingChannel<K> channel, String pattern) {
        return createMono(() -> commandBuilder.keys(channel, pattern));
    }

    /**
     * Find all keys matching the given pattern (legacy overload).
     *
     * @param channel the channel.
     * @param pattern the pattern.
     * @return Long array-reply list of keys matching {@code pattern}.
     * @deprecated Use {@link #keys(KeyStreamingChannel, String)} instead. This legacy overload will be removed in a later
     *             version.
     */
    @Deprecated
    @Override
    public Mono<Long> keysLegacy(KeyStreamingChannel<K> channel, K pattern) {
        return createMono(() -> commandBuilder.keysLegacy(channel, pattern));
    }

    @Override
    public Mono<Date> lastsave() {
        return createMono(commandBuilder::lastsave);
    }

    @Override
    public Mono<V> lindex(K key, long index) {
        return createMono(() -> commandBuilder.lindex(key, index));
    }

    @Override
    public Mono<Long> linsert(K key, boolean before, V pivot, V value) {
        return createMono(() -> commandBuilder.linsert(key, before, pivot, value));
    }

    @Override
    public Mono<Long> llen(K key) {
        return createMono(() -> commandBuilder.llen(key));
    }

    @Override
    public Mono<V> lmove(K source, K destination, LMoveArgs args) {
        return createMono(() -> commandBuilder.lmove(source, destination, args));
    }

    @Override
    public Flux<V> lmovem(K source, K destination, LMovemArgs args) {
        return createDissolvingFlux(() -> commandBuilder.lmovem(source, destination, args));
    }

    @Override
    public Mono<KeyValue<K, List<V>>> lmpop(LMPopArgs args, K... keys) {
        return createMono(() -> commandBuilder.lmpop(args, keys));
    }

    @Override
    public Mono<V> lpop(K key) {
        return createMono(() -> commandBuilder.lpop(key));
    }

    @Override
    public Flux<V> lpop(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.lpop(key, count));
    }

    @Override
    public Mono<Long> lpos(K key, V value) {
        return lpos(key, value, null);
    }

    @Override
    public Mono<Long> lpos(K key, V value, LPosArgs args) {
        return createMono(() -> commandBuilder.lpos(key, value, args));
    }

    @Override
    public Flux<Long> lpos(K key, V value, int count) {
        return lpos(key, value, count, null);
    }

    @Override
    public Flux<Long> lpos(K key, V value, int count, LPosArgs args) {
        return createDissolvingFlux(() -> commandBuilder.lpos(key, value, count, args));
    }

    @Override
    public Mono<Long> lpush(K key, V... values) {
        return createMono(() -> commandBuilder.lpush(key, values));
    }

    @Override
    public Mono<Long> lpushx(K key, V... values) {
        return createMono(() -> commandBuilder.lpushx(key, values));
    }

    @Override
    public Flux<V> lrange(K key, long start, long stop) {
        return createDissolvingFlux(() -> commandBuilder.lrange(key, start, stop));
    }

    @Override
    public Mono<Long> lrange(ValueStreamingChannel<V> channel, K key, long start, long stop) {
        return createMono(() -> commandBuilder.lrange(channel, key, start, stop));
    }

    @Override
    public Mono<Long> lrem(K key, long count, V value) {
        return createMono(() -> commandBuilder.lrem(key, count, value));
    }

    @Override
    public Mono<String> lset(K key, long index, V value) {
        return createMono(() -> commandBuilder.lset(key, index, value));
    }

    @Override
    public Mono<String> ltrim(K key, long start, long stop) {
        return createMono(() -> commandBuilder.ltrim(key, start, stop));
    }

    @Override
    public Mono<Long> memoryUsage(K key) {
        return createMono(() -> commandBuilder.memoryUsage(key));
    }

    @Override
    public Flux<KeyValue<K, V>> mget(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.mgetKeyValue(keys));
    }

    public Flux<KeyValue<K, V>> mget(Iterable<K> keys) {
        return createDissolvingFlux(() -> commandBuilder.mgetKeyValue(keys));
    }

    @Override
    public Mono<Long> mget(KeyValueStreamingChannel<K, V> channel, K... keys) {
        return createMono(() -> commandBuilder.mget(channel, keys));
    }

    public Mono<Long> mget(ValueStreamingChannel<V> channel, Iterable<K> keys) {
        return createMono(() -> commandBuilder.mget(channel, keys));
    }

    public Mono<Long> mget(KeyValueStreamingChannel<K, V> channel, Iterable<K> keys) {
        return createMono(() -> commandBuilder.mget(channel, keys));
    }

    @Override
    public Mono<String> migrate(String host, int port, K key, int db, long timeout) {
        return createMono(() -> commandBuilder.migrate(host, port, key, db, timeout));
    }

    @Override
    public Mono<String> migrate(String host, int port, int db, long timeout, MigrateArgs<K> migrateArgs) {
        return createMono(() -> commandBuilder.migrate(host, port, db, timeout, migrateArgs));
    }

    @Override
    public Mono<Boolean> move(K key, int db) {
        return createMono(() -> commandBuilder.move(key, db));
    }

    @Override
    public Mono<String> mset(Map<K, V> map) {
        return createMono(() -> commandBuilder.mset(map));
    }

    @Override
    public Mono<Boolean> msetnx(Map<K, V> map) {
        return createMono(() -> commandBuilder.msetnx(map));
    }

    @Override
    public Mono<Boolean> msetex(Map<K, V> map, MSetExArgs args) {
        return createMono(() -> commandBuilder.msetex(map, args));
    }

    @Override
    public Mono<String> multi() {
        return createMono(commandBuilder::multi);
    }

    @Override
    public Mono<String> objectEncoding(K key) {
        return createMono(() -> commandBuilder.objectEncoding(key));
    }

    @Override
    public Mono<Long> objectFreq(K key) {
        return createMono(() -> commandBuilder.objectFreq(key));
    }

    @Override
    public Mono<Long> objectIdletime(K key) {
        return createMono(() -> commandBuilder.objectIdletime(key));
    }

    @Override
    public Mono<Long> objectRefcount(K key) {
        return createMono(() -> commandBuilder.objectRefcount(key));
    }

    @Override
    public Mono<Boolean> persist(K key) {
        return createMono(() -> commandBuilder.persist(key));
    }

    @Override
    public Flux<Long> hpersist(K key, K... fields) {
        return createDissolvingFlux(() -> commandBuilder.hpersist(key, fields));
    }

    @Override
    public Mono<Boolean> pexpire(K key, long milliseconds) {
        return pexpire(key, milliseconds, null);
    }

    @Override
    public Mono<Boolean> pexpire(K key, long milliseconds, ExpireArgs expireArgs) {
        return createMono(() -> commandBuilder.pexpire(key, milliseconds, expireArgs));
    }

    @Override
    public Mono<Boolean> pexpire(K key, Duration milliseconds) {
        return pexpire(key, milliseconds, null);
    }

    @Override
    public Mono<Boolean> pexpire(K key, Duration milliseconds, ExpireArgs expireArgs) {
        LettuceAssert.notNull(milliseconds, "Timeout must not be null");
        return pexpire(key, milliseconds.toMillis(), expireArgs);
    }

    @Override
    public Mono<Boolean> pexpireat(K key, Date timestamp) {
        return pexpireat(key, timestamp, null);
    }

    @Override
    public Mono<Boolean> pexpireat(K key, Date timestamp, ExpireArgs expireArgs) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return pexpireat(key, timestamp.getTime(), expireArgs);
    }

    @Override
    public Mono<Boolean> pexpireat(K key, Instant timestamp) {
        return pexpireat(key, timestamp, null);
    }

    @Override
    public Mono<Boolean> pexpireat(K key, Instant timestamp, ExpireArgs expireArgs) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return pexpireat(key, timestamp.toEpochMilli(), expireArgs);
    }

    @Override
    public Mono<Boolean> pexpireat(K key, long timestamp) {
        return pexpireat(key, timestamp, null);
    }

    @Override
    public Mono<Boolean> pexpireat(K key, long timestamp, ExpireArgs expireArgs) {
        return createMono(() -> commandBuilder.pexpireat(key, timestamp, expireArgs));
    }

    @Override
    public Mono<Long> pexpiretime(K key) {
        return createMono(() -> commandBuilder.pexpiretime(key));
    }

    @Override
    public Mono<Long> pfadd(K key, V... values) {
        return createMono(() -> commandBuilder.pfadd(key, values));
    }

    public Mono<Long> pfadd(K key, V value, V... values) {
        return createMono(() -> commandBuilder.pfadd(key, value, values));
    }

    @Override
    public Mono<Long> pfcount(K... keys) {
        return createMono(() -> commandBuilder.pfcount(keys));
    }

    public Mono<Long> pfcount(K key, K... keys) {
        return createMono(() -> commandBuilder.pfcount(key, keys));
    }

    @Override
    public Mono<String> pfmerge(K destkey, K... sourcekeys) {
        return createMono(() -> commandBuilder.pfmerge(destkey, sourcekeys));
    }

    public Mono<String> pfmerge(K destkey, K sourceKey, K... sourcekeys) {
        return createMono(() -> commandBuilder.pfmerge(destkey, sourceKey, sourcekeys));
    }

    @Override
    public Mono<String> ping() {
        return createMono(commandBuilder::ping);
    }

    @Deprecated
    @Override
    public Mono<String> psetex(K key, long milliseconds, V value) {
        return createMono(() -> commandBuilder.psetex(key, milliseconds, value));
    }

    @Override
    public Mono<Long> pttl(K key) {
        return createMono(() -> commandBuilder.pttl(key));
    }

    @Override
    public Mono<Long> publish(K channel, V message) {
        return createMono(() -> commandBuilder.publish(channel, message));
    }

    @Override
    public Flux<K> pubsubChannels() {
        return createDissolvingFlux(commandBuilder::pubsubChannels);
    }

    @Override
    public Flux<K> pubsubChannels(K channel) {
        return createDissolvingFlux(() -> commandBuilder.pubsubChannels(channel));
    }

    @Override
    public Mono<Long> pubsubNumpat() {
        return createMono(commandBuilder::pubsubNumpat);
    }

    @Override
    public Mono<Map<K, Long>> pubsubNumsub(K... channels) {
        return createMono(() -> commandBuilder.pubsubNumsub(channels));
    }

    @Override
    public Flux<K> pubsubShardChannels() {
        return createDissolvingFlux(commandBuilder::pubsubShardChannels);
    }

    @Override
    public Flux<K> pubsubShardChannels(K pattern) {
        return createDissolvingFlux(() -> commandBuilder.pubsubShardChannels(pattern));
    }

    @Override
    public Mono<Map<K, Long>> pubsubShardNumsub(K... shardChannels) {
        return createMono(() -> commandBuilder.pubsubShardNumsub(shardChannels));
    }

    @Override
    public Mono<String> quit() {
        return createMono(commandBuilder::quit);
    }

    @Override
    public Mono<K> randomkey() {
        return createMono(commandBuilder::randomkey);
    }

    @Override
    public Mono<String> readOnly() {
        return createMono(commandBuilder::readOnly);
    }

    @Override
    public Mono<String> readWrite() {
        return createMono(commandBuilder::readWrite);
    }

    @Override
    public Mono<String> rename(K key, K newKey) {
        return createMono(() -> commandBuilder.rename(key, newKey));
    }

    @Override
    public Mono<Boolean> renamenx(K key, K newKey) {
        return createMono(() -> commandBuilder.renamenx(key, newKey));
    }

    @Override
    public Mono<String> replicaof(String host, int port) {
        return createMono(() -> commandBuilder.replicaof(host, port));
    }

    @Override
    public Mono<String> replicaofNoOne() {
        return createMono(() -> commandBuilder.replicaofNoOne());
    }

    @Override
    public Mono<String> restore(K key, long ttl, byte[] value) {
        return createMono(() -> commandBuilder.restore(key, value, RestoreArgs.Builder.ttl(ttl)));
    }

    @Override
    public Mono<String> restore(K key, byte[] value, RestoreArgs args) {
        return createMono(() -> commandBuilder.restore(key, value, args));
    }

    @Override
    public Flux<Object> role() {
        return createDissolvingFlux(commandBuilder::role);
    }

    @Override
    public Mono<V> rpop(K key) {
        return createMono(() -> commandBuilder.rpop(key));
    }

    @Override
    public Flux<V> rpop(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.rpop(key, count));
    }

    @Deprecated
    @Override
    public Mono<V> rpoplpush(K source, K destination) {
        return createMono(() -> commandBuilder.rpoplpush(source, destination));
    }

    @Override
    public Mono<Long> rpush(K key, V... values) {
        return createMono(() -> commandBuilder.rpush(key, values));
    }

    @Override
    public Mono<Long> rpushx(K key, V... values) {
        return createMono(() -> commandBuilder.rpushx(key, values));
    }

    @Override
    public Mono<Long> sadd(K key, V... members) {
        return createMono(() -> commandBuilder.sadd(key, members));
    }

    @Override
    public Mono<String> save() {
        return createMono(commandBuilder::save);
    }

    @Override
    public Mono<Boolean> blessSet(K key, BlessFlag flag) {
        return createMono(() -> commandBuilder.blessSet(key, flag));
    }

    @Override
    public Mono<Boolean> blessClear(K key, BlessFlag flag) {
        return createMono(() -> commandBuilder.blessClear(key, flag));
    }

    @Override
    public Flux<BlessFlag> blessGet(K key) {
        return createDissolvingFlux(() -> commandBuilder.blessGet(key));
    }

    @Override
    public Mono<KeyScanCursor<K>> blessScan(BlessFlag flag) {
        return createMono(() -> commandBuilder.blessScan(flag));
    }

    @Override
    public Mono<KeyScanCursor<K>> blessScan(BlessFlag flag, BlessScanArgs scanArgs) {
        return createMono(() -> commandBuilder.blessScan(flag, scanArgs));
    }

    @Override
    public Mono<KeyScanCursor<K>> blessScan(ScanCursor scanCursor, BlessFlag flag) {
        return createMono(() -> commandBuilder.blessScan(scanCursor, flag));
    }

    @Override
    public Mono<KeyScanCursor<K>> blessScan(ScanCursor scanCursor, BlessFlag flag, BlessScanArgs scanArgs) {
        return createMono(() -> commandBuilder.blessScan(scanCursor, flag, scanArgs));
    }

    @Override
    public Mono<KeyScanCursor<K>> scan() {
        return createMono(commandBuilder::scan);
    }

    @Override
    public Mono<KeyScanCursor<K>> scan(ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.scan(scanArgs));
    }

    @Override
    public Mono<KeyScanCursor<K>> scan(ScanCursor scanCursor, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.scan(scanCursor, scanArgs));
    }

    @Override
    public Mono<KeyScanCursor<K>> scan(ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.scan(scanCursor));
    }

    @Override
    public Mono<StreamScanCursor> scan(KeyStreamingChannel<K> channel) {
        return createMono(() -> commandBuilder.scanStreaming(channel));
    }

    @Override
    public Mono<StreamScanCursor> scan(KeyStreamingChannel<K> channel, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.scanStreaming(channel, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> scan(KeyStreamingChannel<K> channel, ScanCursor scanCursor, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.scanStreaming(channel, scanCursor, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> scan(KeyStreamingChannel<K> channel, ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.scanStreaming(channel, scanCursor));
    }

    @Override
    public Mono<Long> scard(K key) {
        return createMono(() -> commandBuilder.scard(key));
    }

    @Override
    public Flux<Boolean> scriptExists(String... digests) {
        return createDissolvingFlux(() -> commandBuilder.scriptExists(digests));
    }

    @Override
    public Mono<String> scriptFlush() {
        return createMono(commandBuilder::scriptFlush);
    }

    @Override
    public Mono<String> scriptFlush(FlushMode flushMode) {
        return createMono(() -> commandBuilder.scriptFlush(flushMode));
    }

    @Override
    public Mono<String> scriptKill() {
        return createMono(commandBuilder::scriptKill);
    }

    @Override
    public Mono<String> scriptLoad(String script) {
        return scriptLoad(encodeScript(script));
    }

    @Override
    public Mono<String> scriptLoad(byte[] script) {
        return createMono(() -> commandBuilder.scriptLoad(script));
    }

    @Override
    public Flux<V> sdiff(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.sdiff(keys));
    }

    @Override
    public Mono<Long> sdiff(ValueStreamingChannel<V> channel, K... keys) {
        return createMono(() -> commandBuilder.sdiff(channel, keys));
    }

    @Override
    public Mono<Long> sdiffcard(K key1, K key2) {
        return createMono(() -> commandBuilder.sdiffcard(key1, key2));
    }

    @Override
    public Mono<Long> sdiffcard(List<K> keys) {
        return createMono(() -> commandBuilder.sdiffcard(keys));
    }

    @Override
    public Mono<Long> sdiffcard(K key1, K key2, SDiffCardArgs sdiffCardArgs) {
        return createMono(() -> commandBuilder.sdiffcard(key1, key2, sdiffCardArgs));
    }

    @Override
    public Mono<Long> sdiffcard(List<K> keys, SDiffCardArgs sdiffCardArgs) {
        return createMono(() -> commandBuilder.sdiffcard(keys, sdiffCardArgs));
    }

    @Override
    public Mono<Long> sdiffstore(K destination, K... keys) {
        return createMono(() -> commandBuilder.sdiffstore(destination, keys));
    }

    public Mono<String> select(int db) {
        return createMono(() -> commandBuilder.select(db));
    }

    @Override
    public Mono<String> set(K key, V value) {
        return createMono(() -> commandBuilder.set(key, value));
    }

    @Override
    public Mono<String> set(K key, V value, SetArgs setArgs) {
        return createMono(() -> commandBuilder.set(key, value, setArgs));
    }

    @Override
    public Mono<V> setGet(K key, V value) {
        return createMono(() -> commandBuilder.setGet(key, value));
    }

    @Override
    public Mono<V> setGet(K key, V value, SetArgs setArgs) {
        return createMono(() -> commandBuilder.setGet(key, value, setArgs));
    }

    @Override
    public void setTimeout(Duration timeout) {
        connection.setTimeout(timeout);
    }

    @Override
    public Mono<Long> setbit(K key, long offset, int value) {
        return createMono(() -> commandBuilder.setbit(key, offset, value));
    }

    @Deprecated
    @Override
    public Mono<String> setex(K key, long seconds, V value) {
        return createMono(() -> commandBuilder.setex(key, seconds, value));
    }

    @Deprecated
    @Override
    public Mono<Boolean> setnx(K key, V value) {
        return createMono(() -> commandBuilder.setnx(key, value));
    }

    @Override
    public Mono<Long> setrange(K key, long offset, V value) {
        return createMono(() -> commandBuilder.setrange(key, offset, value));
    }

    @Override
    public Mono<Void> shutdown(boolean save) {
        return createMono(() -> commandBuilder.shutdown(save)).then();
    }

    @Override
    public Mono<Void> shutdown(ShutdownArgs args) {
        return createMono(() -> commandBuilder.shutdown(args)).then();
    }

    @Override
    public Flux<V> sinter(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.sinter(keys));
    }

    @Override
    public Mono<Long> sinter(ValueStreamingChannel<V> channel, K... keys) {
        return createMono(() -> commandBuilder.sinter(channel, keys));
    }

    @Override
    public Mono<Long> sintercard(K... keys) {
        return createMono(() -> commandBuilder.sintercard(keys));
    }

    @Override
    public Mono<Long> sintercard(long limit, K... keys) {
        return createMono(() -> commandBuilder.sintercard(limit, keys));
    }

    @Override
    public Mono<Long> sinterstore(K destination, K... keys) {
        return createMono(() -> commandBuilder.sinterstore(destination, keys));
    }

    @Override
    public Mono<Boolean> sismember(K key, V member) {
        return createMono(() -> commandBuilder.sismember(key, member));
    }

    @Override
    public Mono<String> slaveof(String host, int port) {
        return createMono(() -> commandBuilder.slaveof(host, port));
    }

    @Override
    public Mono<String> slaveofNoOne() {
        return createMono(() -> commandBuilder.slaveofNoOne());
    }

    @Override
    public Flux<Object> slowlogGet() {
        return createDissolvingFlux(() -> commandBuilder.slowlogGet());
    }

    @Override
    public Flux<Object> slowlogGet(int count) {
        return createDissolvingFlux(() -> commandBuilder.slowlogGet(count));
    }

    @Override
    public Mono<Long> slowlogLen() {
        return createMono(() -> commandBuilder.slowlogLen());
    }

    @Override
    public Mono<String> slowlogReset() {
        return createMono(() -> commandBuilder.slowlogReset());
    }

    @Override
    public Flux<V> smembers(K key) {
        return createDissolvingFlux(() -> commandBuilder.smembers(key));
    }

    @Override
    public Mono<Long> smembers(ValueStreamingChannel<V> channel, K key) {
        return createMono(() -> commandBuilder.smembers(channel, key));
    }

    @Override
    public Flux<Boolean> smismember(K key, V... members) {
        return createDissolvingFlux(() -> commandBuilder.smismember(key, members));
    }

    @Override
    public Mono<Boolean> smove(K source, K destination, V member) {
        return createMono(() -> commandBuilder.smove(source, destination, member));
    }

    @Override
    public Flux<V> sort(K key) {
        return createDissolvingFlux(() -> commandBuilder.sort(key));
    }

    @Override
    public Mono<Long> sort(ValueStreamingChannel<V> channel, K key) {
        return createMono(() -> commandBuilder.sort(channel, key));
    }

    @Override
    public Flux<V> sort(K key, SortArgs sortArgs) {
        return createDissolvingFlux(() -> commandBuilder.sort(key, sortArgs));
    }

    @Override
    public Mono<Long> sort(ValueStreamingChannel<V> channel, K key, SortArgs sortArgs) {
        return createMono(() -> commandBuilder.sort(channel, key, sortArgs));
    }

    @Override
    public Flux<V> sortReadOnly(K key) {
        return createDissolvingFlux(() -> commandBuilder.sortReadOnly(key));
    }

    @Override
    public Mono<Long> sortReadOnly(ValueStreamingChannel<V> channel, K key) {
        return createMono(() -> commandBuilder.sortReadOnly(channel, key));
    }

    @Override
    public Flux<V> sortReadOnly(K key, SortArgs sortArgs) {
        return createDissolvingFlux(() -> commandBuilder.sortReadOnly(key, sortArgs));
    }

    @Override
    public Mono<Long> sortReadOnly(ValueStreamingChannel<V> channel, K key, SortArgs sortArgs) {
        return createMono(() -> commandBuilder.sortReadOnly(channel, key, sortArgs));
    }

    @Override
    public Mono<Long> sortStore(K key, SortArgs sortArgs, K destination) {
        return createMono(() -> commandBuilder.sortStore(key, sortArgs, destination));
    }

    @Override
    public Mono<V> spop(K key) {
        return createMono(() -> commandBuilder.spop(key));
    }

    @Override
    public Flux<V> spop(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.spop(key, count));
    }

    @Override
    public Mono<Long> spublish(K shardChannel, V message) {
        return createMono(() -> commandBuilder.spublish(shardChannel, message));
    }

    @Override
    public Mono<V> srandmember(K key) {
        return createMono(() -> commandBuilder.srandmember(key));
    }

    @Override
    public Flux<V> srandmember(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.srandmember(key, count));
    }

    @Override
    public Mono<Long> srandmember(ValueStreamingChannel<V> channel, K key, long count) {
        return createMono(() -> commandBuilder.srandmember(channel, key, count));
    }

    @Override
    public Mono<Long> srem(K key, V... members) {
        return createMono(() -> commandBuilder.srem(key, members));
    }

    @Override
    public Mono<ValueScanCursor<V>> sscan(K key) {
        return createMono(() -> commandBuilder.sscan(key));
    }

    @Override
    public Mono<ValueScanCursor<V>> sscan(K key, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.sscan(key, scanArgs));
    }

    @Override
    public Mono<ValueScanCursor<V>> sscan(K key, ScanCursor scanCursor, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.sscan(key, scanCursor, scanArgs));
    }

    @Override
    public Mono<ValueScanCursor<V>> sscan(K key, ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.sscan(key, scanCursor));
    }

    @Override
    public Mono<StreamScanCursor> sscan(ValueStreamingChannel<V> channel, K key) {
        return createMono(() -> commandBuilder.sscanStreaming(channel, key));
    }

    @Override
    public Mono<StreamScanCursor> sscan(ValueStreamingChannel<V> channel, K key, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.sscanStreaming(channel, key, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> sscan(ValueStreamingChannel<V> channel, K key, ScanCursor scanCursor, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.sscanStreaming(channel, key, scanCursor, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> sscan(ValueStreamingChannel<V> channel, K key, ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.sscanStreaming(channel, key, scanCursor));
    }

    @Override
    public Mono<Long> strlen(K key) {
        return createMono(() -> commandBuilder.strlen(key));
    }

    @Override
    public Mono<StringMatchResult> stralgoLcs(StrAlgoArgs strAlgoArgs) {
        return createMono(() -> commandBuilder.stralgoLcs(strAlgoArgs));
    }

    @Override
    @Deprecated
    public Mono<StringMatchResult> lcs(LcsArgs lcsArgs) {
        return createMono(() -> commandBuilder.lcs(lcsArgs));
    }

    @Override
    public Mono<V> lcs(K key1, K key2) {
        return createMono(() -> commandBuilder.lcs(key1, key2));
    }

    @Override
    public Mono<StringMatchResult> lcs(K key1, K key2, LcsArgs lcsArgs) {
        return createMono(() -> commandBuilder.lcs(key1, key2, lcsArgs));
    }

    @Override
    public Flux<V> sunion(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.sunion(keys));
    }

    @Override
    public Mono<Long> sunion(ValueStreamingChannel<V> channel, K... keys) {
        return createMono(() -> commandBuilder.sunion(channel, keys));
    }

    @Override
    public Mono<Long> sunioncard(K key1, K key2) {
        return createMono(() -> commandBuilder.sunioncard(key1, key2));
    }

    @Override
    public Mono<Long> sunioncard(List<K> keys) {
        return createMono(() -> commandBuilder.sunioncard(keys));
    }

    @Override
    public Mono<Long> sunioncard(K key1, K key2, SUnionCardArgs sunionCardArgs) {
        return createMono(() -> commandBuilder.sunioncard(key1, key2, sunionCardArgs));
    }

    @Override
    public Mono<Long> sunioncard(List<K> keys, SUnionCardArgs sunionCardArgs) {
        return createMono(() -> commandBuilder.sunioncard(keys, sunionCardArgs));
    }

    @Override
    public Mono<Long> sunionstore(K destination, K... keys) {
        return createMono(() -> commandBuilder.sunionstore(destination, keys));
    }

    public Mono<String> swapdb(int db1, int db2) {
        return createMono(() -> commandBuilder.swapdb(db1, db2));
    }

    @Override
    public Flux<V> time() {
        return createDissolvingFlux(commandBuilder::time);
    }

    @Override
    public Mono<Long> touch(K... keys) {
        return createMono(() -> commandBuilder.touch(keys));
    }

    public Mono<Long> touch(Iterable<K> keys) {
        return createMono(() -> commandBuilder.touch(keys));
    }

    @Override
    public Mono<Long> ttl(K key) {
        return createMono(() -> commandBuilder.ttl(key));
    }

    @Override
    public Mono<String> type(K key) {
        return createMono(() -> commandBuilder.type(key));
    }

    @Override
    public Mono<Long> unlink(K... keys) {
        return createMono(() -> commandBuilder.unlink(keys));
    }

    public Mono<Long> unlink(Iterable<K> keys) {
        return createMono(() -> commandBuilder.unlink(keys));
    }

    @Override
    public Mono<Boolean> copy(K source, K destination) {
        return createMono(() -> commandBuilder.copy(source, destination));
    }

    @Override
    public Mono<Boolean> copy(K source, K destination, CopyArgs copyArgs) {
        return createMono(() -> commandBuilder.copy(source, destination, copyArgs));
    }

    @Override
    public Mono<String> unwatch() {
        return createMono(commandBuilder::unwatch);
    }

    @Override
    public Mono<Long> waitForReplication(int replicas, long timeout) {
        return createMono(() -> commandBuilder.wait(replicas, timeout));
    }

    @Override
    public Mono<String> watch(K... keys) {
        return createMono(() -> commandBuilder.watch(keys));
    }

    @Override
    public Mono<Long> xack(K key, K group, String... messageIds) {
        return createMono(() -> commandBuilder.xack(key, group, messageIds));
    }

    @Override
    public Flux<StreamEntryDeletionResult> xackdel(K key, K group, String... messageIds) {
        return createDissolvingFlux(() -> commandBuilder.xackdel(key, group, messageIds));
    }

    @Override
    public Flux<StreamEntryDeletionResult> xackdel(K key, K group, StreamDeletionPolicy policy, String... messageIds) {
        return createDissolvingFlux(() -> commandBuilder.xackdel(key, group, policy, messageIds));
    }

    @Override
    public Mono<Long> xnack(K key, K group, XNackMode mode, String messageId) {
        return createMono(() -> commandBuilder.xnack(key, group, mode, messageId));
    }

    @Override
    public Mono<Long> xnack(K key, K group, XNackMode mode, String... messageIds) {
        return createMono(() -> commandBuilder.xnack(key, group, mode, messageIds));
    }

    @Override
    public Mono<String> xadd(K key, Map<K, V> body) {
        return createMono(() -> commandBuilder.xadd(key, null, body));
    }

    @Override
    public Mono<String> xadd(K key, XAddArgs args, Map<K, V> body) {
        return createMono(() -> commandBuilder.xadd(key, args, body));
    }

    @Override
    public Mono<String> xadd(K key, Object... keysAndValues) {
        return createMono(() -> commandBuilder.xadd(key, null, keysAndValues));
    }

    @Override
    public Mono<String> xadd(K key, XAddArgs args, Object... keysAndValues) {
        return createMono(() -> commandBuilder.xadd(key, args, keysAndValues));
    }

    @Override
    public Mono<ClaimedMessages<K, V>> xautoclaim(K key, XAutoClaimArgs<K> args) {
        return createMono(() -> commandBuilder.xautoclaim(key, args));
    }

    @Override
    public Mono<String> xcfgset(K key, XCfgSetArgs args) {
        return createMono(() -> commandBuilder.xcfgset(key, args));
    }

    @Override
    public Flux<StreamMessage<K, V>> xclaim(K key, Consumer<K> consumer, long minIdleTime, String... messageIds) {
        return createDissolvingFlux(
                () -> commandBuilder.xclaim(key, consumer, XClaimArgs.Builder.minIdleTime(minIdleTime), messageIds));
    }

    @Override
    public Flux<StreamMessage<K, V>> xclaim(K key, Consumer<K> consumer, XClaimArgs args, String... messageIds) {
        return createDissolvingFlux(() -> commandBuilder.xclaim(key, consumer, args, messageIds));
    }

    @Override
    public Mono<Long> xdel(K key, String... messageIds) {
        return createMono(() -> commandBuilder.xdel(key, messageIds));
    }

    @Override
    public Flux<StreamEntryDeletionResult> xdelex(K key, String... messageIds) {
        return createDissolvingFlux(() -> commandBuilder.xdelex(key, messageIds));
    }

    @Override
    public Flux<StreamEntryDeletionResult> xdelex(K key, StreamDeletionPolicy policy, String... messageIds) {
        return createDissolvingFlux(() -> commandBuilder.xdelex(key, policy, messageIds));
    }

    @Override
    public Mono<String> xgroupCreate(XReadArgs.StreamOffset<K> streamOffset, K group) {
        return createMono(() -> commandBuilder.xgroupCreate(streamOffset, group, null));
    }

    @Override
    public Mono<String> xgroupCreate(XReadArgs.StreamOffset<K> streamOffset, K group, XGroupCreateArgs args) {
        return createMono(() -> commandBuilder.xgroupCreate(streamOffset, group, args));
    }

    @Override
    public Mono<Boolean> xgroupCreateconsumer(K key, Consumer<K> consumer) {
        return createMono(() -> commandBuilder.xgroupCreateconsumer(key, consumer));
    }

    @Override
    public Mono<Long> xgroupDelconsumer(K key, Consumer<K> consumer) {
        return createMono(() -> commandBuilder.xgroupDelconsumer(key, consumer));
    }

    @Override
    public Mono<Boolean> xgroupDestroy(K key, K group) {
        return createMono(() -> commandBuilder.xgroupDestroy(key, group));
    }

    @Override
    public Mono<String> xgroupSetid(XReadArgs.StreamOffset<K> streamOffset, K group) {
        return createMono(() -> commandBuilder.xgroupSetid(streamOffset, group));
    }

    @Override
    public Mono<String> xgroupSetid(XReadArgs.StreamOffset<K> streamOffset, K group, long entriesRead) {
        return createMono(() -> commandBuilder.xgroupSetid(streamOffset, group, entriesRead));
    }

    @Override
    public Flux<Object> xinfoStream(K key) {
        return createDissolvingFlux(() -> commandBuilder.xinfoStream(key));
    }

    @Override
    public Flux<Object> xinfoGroups(K key) {
        return createDissolvingFlux(() -> commandBuilder.xinfoGroups(key));
    }

    @Override
    public Flux<Object> xinfoConsumers(K key, K group) {
        return createDissolvingFlux(() -> commandBuilder.xinfoConsumers(key, group));
    }

    @Override
    public Mono<Long> xlen(K key) {
        return createMono(() -> commandBuilder.xlen(key));
    }

    @Override
    public Mono<PendingMessages> xpending(K key, K group) {
        return createMono(() -> commandBuilder.xpending(key, group));
    }

    @Override
    public Flux<PendingMessage> xpending(K key, K group, Range<String> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.xpending(key, group, range, limit));
    }

    @Override
    public Flux<PendingMessage> xpending(K key, Consumer<K> consumer, Range<String> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.xpending(key, consumer, range, limit));
    }

    @Override
    public Flux<PendingMessage> xpending(K key, XPendingArgs<K> args) {
        return createDissolvingFlux(() -> commandBuilder.xpending(key, args));
    }

    @Override
    public Flux<StreamMessage<K, V>> xrange(K key, Range<String> range) {
        return createDissolvingFlux(() -> commandBuilder.xrange(key, range, Limit.unlimited()));
    }

    @Override
    public Flux<StreamMessage<K, V>> xrange(K key, Range<String> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.xrange(key, range, limit));
    }

    @Override
    public Flux<StreamMessage<K, V>> xread(XReadArgs.StreamOffset<K>... streams) {
        return createDissolvingFlux(() -> commandBuilder.xread(null, streams));
    }

    @Override
    public Flux<StreamMessage<K, V>> xread(XReadArgs args, XReadArgs.StreamOffset<K>... streams) {
        return createDissolvingFlux(() -> commandBuilder.xread(args, streams));
    }

    @Override
    public Flux<StreamMessage<K, V>> xreadgroup(Consumer<K> consumer, XReadArgs.StreamOffset<K>... streams) {
        return createDissolvingFlux(() -> commandBuilder.xreadgroup(consumer, null, streams));
    }

    @Override
    public Flux<StreamMessage<K, V>> xreadgroup(Consumer<K> consumer, XReadArgs args, XReadArgs.StreamOffset<K>... streams) {
        return createDissolvingFlux(() -> commandBuilder.xreadgroup(consumer, args, streams));
    }

    @Override
    public Flux<StreamMessage<K, V>> xrevrange(K key, Range<String> range) {
        return xrevrange(key, range, Limit.unlimited());
    }

    @Override
    public Flux<StreamMessage<K, V>> xrevrange(K key, Range<String> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.xrevrange(key, range, limit));
    }

    @Override
    public Mono<Long> xtrim(K key, long count) {
        return xtrim(key, false, count);
    }

    @Override
    public Mono<Long> xtrim(K key, boolean approximateTrimming, long count) {
        return createMono(() -> commandBuilder.xtrim(key, approximateTrimming, count));
    }

    @Override
    public Mono<Long> xtrim(K key, XTrimArgs args) {
        return createMono(() -> commandBuilder.xtrim(key, args));
    }

    @Override
    public Mono<KeyValue<K, ScoredValue<V>>> bzmpop(long timeout, ZPopArgs args, K... keys) {
        return createMono(() -> commandBuilder.bzmpop(timeout, args, keys));
    }

    @Override
    public Mono<KeyValue<K, List<ScoredValue<V>>>> bzmpop(long timeout, long count, ZPopArgs args, K... keys) {
        return createMono(() -> commandBuilder.bzmpop(timeout, count, args, keys));
    }

    @Override
    public Mono<KeyValue<K, ScoredValue<V>>> bzmpop(double timeout, ZPopArgs args, K... keys) {
        return createMono(() -> commandBuilder.bzmpop(timeout, args, keys));
    }

    @Override
    public Mono<KeyValue<K, List<ScoredValue<V>>>> bzmpop(double timeout, int count, ZPopArgs args, K... keys) {
        return createMono(() -> commandBuilder.bzmpop(timeout, count, args, keys));
    }

    @Override
    public Mono<KeyValue<K, ScoredValue<V>>> bzpopmin(long timeout, K... keys) {
        return createMono(() -> commandBuilder.bzpopmin(timeout, keys));
    }

    @Override
    public Mono<KeyValue<K, ScoredValue<V>>> bzpopmin(double timeout, K... keys) {
        return createMono(() -> commandBuilder.bzpopmin(timeout, keys));
    }

    @Override
    public Mono<KeyValue<K, ScoredValue<V>>> bzpopmax(long timeout, K... keys) {
        return createMono(() -> commandBuilder.bzpopmax(timeout, keys));
    }

    @Override
    public Mono<KeyValue<K, ScoredValue<V>>> bzpopmax(double timeout, K... keys) {
        return createMono(() -> commandBuilder.bzpopmax(timeout, keys));
    }

    @Override
    public Mono<Long> zadd(K key, double score, V member) {
        return createMono(() -> commandBuilder.zadd(key, null, score, member));
    }

    @Override
    public Mono<Long> zadd(K key, Object... scoresAndValues) {
        return createMono(() -> commandBuilder.zadd(key, null, scoresAndValues));
    }

    @Override
    public Mono<Long> zadd(K key, ScoredValue<V>... scoredValues) {
        return createMono(() -> commandBuilder.zadd(key, null, (Object[]) scoredValues));
    }

    @Override
    public Mono<Long> zadd(K key, ZAddArgs zAddArgs, double score, V member) {
        return createMono(() -> commandBuilder.zadd(key, zAddArgs, score, member));
    }

    @Override
    public Mono<Long> zadd(K key, ZAddArgs zAddArgs, Object... scoresAndValues) {
        return createMono(() -> commandBuilder.zadd(key, zAddArgs, scoresAndValues));
    }

    @Override
    public Mono<Long> zadd(K key, ZAddArgs zAddArgs, ScoredValue<V>... scoredValues) {
        return createMono(() -> commandBuilder.zadd(key, zAddArgs, (Object[]) scoredValues));
    }

    @Override
    public Mono<Double> zaddincr(K key, double score, V member) {
        return createMono(() -> commandBuilder.zaddincr(key, null, score, member));
    }

    @Override
    public Mono<Double> zaddincr(K key, ZAddArgs zAddArgs, double score, V member) {
        return createMono(() -> commandBuilder.zaddincr(key, zAddArgs, score, member));
    }

    @Override
    public Mono<Long> zcard(K key) {
        return createMono(() -> commandBuilder.zcard(key));
    }

    public Mono<Long> zcount(K key, double min, double max) {
        return createMono(() -> commandBuilder.zcount(key, min, max));
    }

    @Override
    public Mono<Long> zcount(K key, String min, String max) {
        return createMono(() -> commandBuilder.zcount(key, min, max));
    }

    @Override
    public Mono<Long> zcount(K key, Range<? extends Number> range) {
        return createMono(() -> commandBuilder.zcount(key, range));
    }

    @Override
    public Flux<V> zdiff(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zdiff(keys));
    }

    @Override
    public Mono<Long> zdiffstore(K destKey, K... srcKeys) {
        return createMono(() -> commandBuilder.zdiffstore(destKey, srcKeys));
    }

    @Override
    public Flux<ScoredValue<V>> zdiffWithScores(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zdiffWithScores(keys));
    }

    @Override
    public Mono<Double> zincrby(K key, double amount, V member) {
        return createMono(() -> commandBuilder.zincrby(key, amount, member));
    }

    @Override
    public Flux<V> zinter(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zinter(keys));
    }

    @Override
    public Flux<V> zinter(ZAggregateArgs aggregateArgs, K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zinter(aggregateArgs, keys));
    }

    @Override
    public Mono<Long> zintercard(K... keys) {
        return createMono(() -> commandBuilder.zintercard(keys));
    }

    @Override
    public Mono<Long> zintercard(long limit, K... keys) {
        return createMono(() -> commandBuilder.zintercard(limit, keys));
    }

    @Override
    public Flux<ScoredValue<V>> zinterWithScores(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zinterWithScores(keys));
    }

    @Override
    public Flux<ScoredValue<V>> zinterWithScores(ZAggregateArgs aggregateArgs, K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zinterWithScores(aggregateArgs, keys));
    }

    @Override
    public Mono<Long> zinterstore(K destination, K... keys) {
        return createMono(() -> commandBuilder.zinterstore(destination, keys));
    }

    @Override
    public Mono<Long> zinterstore(K destination, ZStoreArgs zStoreArgs, K... keys) {
        return createMono(() -> commandBuilder.zinterstore(destination, zStoreArgs, keys));
    }

    @Override
    public Mono<Long> zlexcount(K key, String min, String max) {
        return createMono(() -> commandBuilder.zlexcount(key, min, max));
    }

    @Override
    public Mono<Long> zlexcount(K key, Range<? extends V> range) {
        return createMono(() -> commandBuilder.zlexcount(key, range));
    }

    @Override
    public Mono<List<Double>> zmscore(K key, V... members) {
        return createMono(() -> commandBuilder.zmscore(key, members));
    }

    @Override
    public Flux<ScoredValue<V>> zmove(K source, K destination, ZMoveArgs args) {
        return createDissolvingFlux(() -> commandBuilder.zmove(source, destination, args));
    }

    @Override
    public Flux<ScoredValue<V>> bzmove(K source, K destination, BZMoveArgs args) {
        return createDissolvingFlux(() -> commandBuilder.bzmove(source, destination, args));
    }

    @Override
    public Mono<ScoredValue<V>> zmovemember(K source, K destination, V member) {
        return createMono(() -> commandBuilder.zmovemember(source, destination, member));
    }

    @Override
    public Flux<ScoredValue<V>> zmovemember(K source, K destination, V... members) {
        return createDissolvingFlux(() -> commandBuilder.zmovemember(source, destination, members));
    }

    @Override
    public Mono<ScoredValue<V>> zmovemember(K source, K destination, ZMoveMemberArgs args, V member) {
        return createMono(() -> commandBuilder.zmovemember(source, destination, args, member));
    }

    @Override
    public Flux<ScoredValue<V>> zmovemember(K source, K destination, ZMoveMemberArgs args, V... members) {
        return createDissolvingFlux(() -> commandBuilder.zmovemember(source, destination, args, members));
    }

    @Override
    public Mono<KeyValue<K, ScoredValue<V>>> zmpop(ZPopArgs args, K... keys) {
        return createMono(() -> commandBuilder.zmpop(args, keys));
    }

    @Override
    public Mono<KeyValue<K, List<ScoredValue<V>>>> zmpop(int count, ZPopArgs args, K... keys) {
        return createMono(() -> commandBuilder.zmpop(count, args, keys));
    }

    @Override
    public Mono<ScoredValue<V>> zpopmin(K key) {
        return createMono(() -> commandBuilder.zpopmin(key));
    }

    @Override
    public Flux<ScoredValue<V>> zpopmin(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.zpopmin(key, count));
    }

    @Override
    public Mono<ScoredValue<V>> zpopmax(K key) {
        return createMono(() -> commandBuilder.zpopmax(key));
    }

    @Override
    public Flux<ScoredValue<V>> zpopmax(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.zpopmax(key, count));
    }

    @Override
    public Mono<V> zrandmember(K key) {
        return createMono(() -> commandBuilder.zrandmember(key));
    }

    @Override
    public Flux<V> zrandmember(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrandmember(key, count));
    }

    @Override
    public Mono<ScoredValue<V>> zrandmemberWithScores(K key) {
        return createMono(() -> commandBuilder.zrandmemberWithScores(key));
    }

    @Override
    public Flux<ScoredValue<V>> zrandmemberWithScores(K key, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrandmemberWithScores(key, count));
    }

    @Override
    public Flux<V> zrange(K key, long start, long stop) {
        return createDissolvingFlux(() -> commandBuilder.zrange(key, start, stop));
    }

    @Override
    public Mono<Long> zrange(ValueStreamingChannel<V> channel, K key, long start, long stop) {
        return createMono(() -> commandBuilder.zrange(channel, key, start, stop));
    }

    @Override
    public Flux<ScoredValue<V>> zrangeWithScores(K key, long start, long stop) {
        return createDissolvingFlux(() -> commandBuilder.zrangeWithScores(key, start, stop));
    }

    @Override
    public Mono<Long> zrangeWithScores(ScoredValueStreamingChannel<V> channel, K key, long start, long stop) {
        return createMono(() -> commandBuilder.zrangeWithScores(channel, key, start, stop));
    }

    @Override
    public Flux<V> zrange(K key, ZRange.ByIndex range) {
        return createDissolvingFlux(() -> commandBuilder.zrange(key, range));
    }

    @Override
    public Flux<V> zrange(K key, ZRange.ByScore range) {
        return createDissolvingFlux(() -> commandBuilder.zrange(key, range));
    }

    @Override
    public Flux<V> zrange(K key, ZRange.ByLex<? extends V> range) {
        return createDissolvingFlux(() -> commandBuilder.zrange(key, range));
    }

    @Override
    public Flux<ScoredValue<V>> zrangeWithScores(K key, ZRange.ByIndex range) {
        return createDissolvingFlux(() -> commandBuilder.zrangeWithScores(key, range));
    }

    @Override
    public Flux<ScoredValue<V>> zrangeWithScores(K key, ZRange.ByScore range) {
        return createDissolvingFlux(() -> commandBuilder.zrangeWithScores(key, range));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebylex(K key, String min, String max) {
        return createDissolvingFlux(() -> commandBuilder.zrangebylex(key, min, max));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebylex(K key, Range<? extends V> range) {
        return createDissolvingFlux(() -> commandBuilder.zrangebylex(key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebylex(K key, String min, String max, long offset, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrangebylex(key, min, max, offset, count));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebylex(K key, Range<? extends V> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.zrangebylex(key, range, limit));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebyscore(K key, double min, double max) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscore(key, min, max));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebyscore(K key, String min, String max) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscore(key, min, max));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebyscore(K key, double min, double max, long offset, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscore(key, min, max, offset, count));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebyscore(K key, String min, String max, long offset, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscore(key, min, max, offset, count));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebyscore(K key, Range<? extends Number> range) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscore(key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Flux<V> zrangebyscore(K key, Range<? extends Number> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscore(key, range, limit));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscore(ValueStreamingChannel<V> channel, K key, double min, double max) {
        return createMono(() -> commandBuilder.zrangebyscore(channel, key, min, max));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscore(ValueStreamingChannel<V> channel, K key, String min, String max) {
        return createMono(() -> commandBuilder.zrangebyscore(channel, key, min, max));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscore(ValueStreamingChannel<V> channel, K key, double min, double max, long offset, long count) {
        return createMono(() -> commandBuilder.zrangebyscore(channel, key, min, max, offset, count));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscore(ValueStreamingChannel<V> channel, K key, Range<? extends Number> range) {
        return createMono(() -> commandBuilder.zrangebyscore(channel, key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscore(ValueStreamingChannel<V> channel, K key, String min, String max, long offset, long count) {
        return createMono(() -> commandBuilder.zrangebyscore(channel, key, min, max, offset, count));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscore(ValueStreamingChannel<V> channel, K key, Range<? extends Number> range, Limit limit) {
        return createMono(() -> commandBuilder.zrangebyscore(channel, key, range, limit));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrangebyscoreWithScores(K key, double min, double max) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscoreWithScores(key, min, max));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrangebyscoreWithScores(K key, String min, String max) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscoreWithScores(key, min, max));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrangebyscoreWithScores(K key, double min, double max, long offset, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscoreWithScores(key, min, max, offset, count));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrangebyscoreWithScores(K key, String min, String max, long offset, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscoreWithScores(key, min, max, offset, count));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrangebyscoreWithScores(K key, Range<? extends Number> range) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscoreWithScores(key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrangebyscoreWithScores(K key, Range<? extends Number> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.zrangebyscoreWithScores(key, range, limit));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, double min, double max) {
        return createMono(() -> commandBuilder.zrangebyscoreWithScores(channel, key, min, max));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, String min, String max) {
        return createMono(() -> commandBuilder.zrangebyscoreWithScores(channel, key, min, max));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, Range<? extends Number> range) {
        return createMono(() -> commandBuilder.zrangebyscoreWithScores(channel, key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, double min, double max,
            long offset, long count) {
        return createMono(() -> commandBuilder.zrangebyscoreWithScores(channel, key, min, max, offset, count));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, String min, String max,
            long offset, long count) {
        return createMono(() -> commandBuilder.zrangebyscoreWithScores(channel, key, min, max, offset, count));
    }

    @Deprecated
    @Override
    public Mono<Long> zrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, Range<? extends Number> range,
            Limit limit) {
        return createMono(() -> commandBuilder.zrangebyscoreWithScores(channel, key, range, limit));
    }

    @Override
    public Mono<Long> zrangestore(K dstKey, K srcKey, Range<Long> range) {
        return createMono(() -> commandBuilder.zrangestore(dstKey, srcKey, range, false));
    }

    @Override
    public Mono<Long> zrangestorebylex(K dstKey, K srcKey, Range<? extends V> range, Limit limit) {
        return createMono(() -> commandBuilder.zrangestorebylex(dstKey, srcKey, range, limit, false));
    }

    @Override
    public Mono<Long> zrangestorebyscore(K dstKey, K srcKey, Range<? extends Number> range, Limit limit) {
        return createMono(() -> commandBuilder.zrangestorebyscore(dstKey, srcKey, range, limit, false));
    }

    @Override
    public Mono<Long> zrank(K key, V member) {
        return createMono(() -> commandBuilder.zrank(key, member));
    }

    @Override
    public Mono<ScoredValue<Long>> zrankWithScore(K key, V member) {
        return createMono(() -> commandBuilder.zrankWithScore(key, member));
    }

    @Override
    public Mono<Long> zrem(K key, V... members) {
        return createMono(() -> commandBuilder.zrem(key, members));
    }

    @Override
    public Mono<Long> zremrangebylex(K key, String min, String max) {
        return createMono(() -> commandBuilder.zremrangebylex(key, min, max));
    }

    @Override
    public Mono<Long> zremrangebylex(K key, Range<? extends V> range) {
        return createMono(() -> commandBuilder.zremrangebylex(key, range));
    }

    @Override
    public Mono<Long> zremrangebyrank(K key, long start, long stop) {
        return createMono(() -> commandBuilder.zremrangebyrank(key, start, stop));
    }

    @Override
    public Mono<Long> zremrangebyscore(K key, double min, double max) {
        return createMono(() -> commandBuilder.zremrangebyscore(key, min, max));
    }

    @Override
    public Mono<Long> zremrangebyscore(K key, String min, String max) {
        return createMono(() -> commandBuilder.zremrangebyscore(key, min, max));
    }

    @Override
    public Mono<Long> zremrangebyscore(K key, Range<? extends Number> range) {
        return createMono(() -> commandBuilder.zremrangebyscore(key, range));
    }

    @Deprecated
    @Override
    public Flux<V> zrevrange(K key, long start, long stop) {
        return createDissolvingFlux(() -> commandBuilder.zrevrange(key, start, stop));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrange(ValueStreamingChannel<V> channel, K key, long start, long stop) {
        return createMono(() -> commandBuilder.zrevrange(channel, key, start, stop));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrevrangeWithScores(K key, long start, long stop) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangeWithScores(key, start, stop));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangeWithScores(ScoredValueStreamingChannel<V> channel, K key, long start, long stop) {
        return createMono(() -> commandBuilder.zrevrangeWithScores(channel, key, start, stop));
    }

    @Deprecated
    @Override
    public Flux<V> zrevrangebylex(K key, Range<? extends V> range) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebylex(key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Flux<V> zrevrangebylex(K key, Range<? extends V> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebylex(key, range, limit));
    }

    @Deprecated
    @Override
    public Flux<V> zrevrangebyscore(K key, double max, double min) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscore(key, max, min));
    }

    @Deprecated
    @Override
    public Flux<V> zrevrangebyscore(K key, String max, String min) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscore(key, max, min));
    }

    @Deprecated
    @Override
    public Flux<V> zrevrangebyscore(K key, Range<? extends Number> range) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscore(key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Flux<V> zrevrangebyscore(K key, double max, double min, long offset, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscore(key, max, min, offset, count));
    }

    @Deprecated
    @Override
    public Flux<V> zrevrangebyscore(K key, String max, String min, long offset, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscore(key, max, min, offset, count));
    }

    @Deprecated
    @Override
    public Flux<V> zrevrangebyscore(K key, Range<? extends Number> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscore(key, range, limit));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscore(ValueStreamingChannel<V> channel, K key, double max, double min) {
        return createMono(() -> commandBuilder.zrevrangebyscore(channel, key, max, min));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscore(ValueStreamingChannel<V> channel, K key, String max, String min) {
        return createMono(() -> commandBuilder.zrevrangebyscore(channel, key, max, min));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscore(ValueStreamingChannel<V> channel, K key, Range<? extends Number> range) {
        return createMono(() -> commandBuilder.zrevrangebyscore(channel, key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscore(ValueStreamingChannel<V> channel, K key, double max, double min, long offset,
            long count) {
        return createMono(() -> commandBuilder.zrevrangebyscore(channel, key, max, min, offset, count));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscore(ValueStreamingChannel<V> channel, K key, String max, String min, long offset,
            long count) {
        return createMono(() -> commandBuilder.zrevrangebyscore(channel, key, max, min, offset, count));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscore(ValueStreamingChannel<V> channel, K key, Range<? extends Number> range, Limit limit) {
        return createMono(() -> commandBuilder.zrevrangebyscore(channel, key, range, limit));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrevrangebyscoreWithScores(K key, double max, double min) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscoreWithScores(key, max, min));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrevrangebyscoreWithScores(K key, String max, String min) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscoreWithScores(key, max, min));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrevrangebyscoreWithScores(K key, Range<? extends Number> range) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscoreWithScores(key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrevrangebyscoreWithScores(K key, double max, double min, long offset, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscoreWithScores(key, max, min, offset, count));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrevrangebyscoreWithScores(K key, String max, String min, long offset, long count) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscoreWithScores(key, max, min, offset, count));
    }

    @Deprecated
    @Override
    public Flux<ScoredValue<V>> zrevrangebyscoreWithScores(K key, Range<? extends Number> range, Limit limit) {
        return createDissolvingFlux(() -> commandBuilder.zrevrangebyscoreWithScores(key, range, limit));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, double max, double min) {
        return createMono(() -> commandBuilder.zrevrangebyscoreWithScores(channel, key, max, min));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, String max, String min) {
        return createMono(() -> commandBuilder.zrevrangebyscoreWithScores(channel, key, max, min));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, Range<? extends Number> range) {
        return createMono(() -> commandBuilder.zrevrangebyscoreWithScores(channel, key, range, Limit.unlimited()));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, double max, double min,
            long offset, long count) {
        return createMono(() -> commandBuilder.zrevrangebyscoreWithScores(channel, key, max, min, offset, count));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, String max, String min,
            long offset, long count) {
        return createMono(() -> commandBuilder.zrevrangebyscoreWithScores(channel, key, max, min, offset, count));
    }

    @Deprecated
    @Override
    public Mono<Long> zrevrangebyscoreWithScores(ScoredValueStreamingChannel<V> channel, K key, Range<? extends Number> range,
            Limit limit) {
        return createMono(() -> commandBuilder.zrevrangebyscoreWithScores(channel, key, range, limit));
    }

    @Override
    public Mono<Long> zrevrangestore(K dstKey, K srcKey, Range<Long> range) {
        return createMono(() -> commandBuilder.zrangestore(dstKey, srcKey, range, true));
    }

    @Override
    public Mono<Long> zrevrangestorebylex(K dstKey, K srcKey, Range<? extends V> range, Limit limit) {
        return createMono(() -> commandBuilder.zrangestorebylex(dstKey, srcKey, range, limit, true));
    }

    @Override
    public Mono<Long> zrevrangestorebyscore(K dstKey, K srcKey, Range<? extends Number> range, Limit limit) {
        return createMono(() -> commandBuilder.zrangestorebyscore(dstKey, srcKey, range, limit, true));
    }

    @Override
    public Mono<Long> zrevrank(K key, V member) {
        return createMono(() -> commandBuilder.zrevrank(key, member));
    }

    @Override
    public Mono<ScoredValue<Long>> zrevrankWithScore(K key, V member) {
        return createMono(() -> commandBuilder.zrevrankWithScore(key, member));
    }

    @Override
    public Mono<ScoredValueScanCursor<V>> zscan(K key) {
        return createMono(() -> commandBuilder.zscan(key));
    }

    @Override
    public Mono<ScoredValueScanCursor<V>> zscan(K key, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.zscan(key, scanArgs));
    }

    @Override
    public Mono<ScoredValueScanCursor<V>> zscan(K key, ScanCursor scanCursor, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.zscan(key, scanCursor, scanArgs));
    }

    @Override
    public Mono<ScoredValueScanCursor<V>> zscan(K key, ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.zscan(key, scanCursor));
    }

    @Override
    public Mono<StreamScanCursor> zscan(ScoredValueStreamingChannel<V> channel, K key) {
        return createMono(() -> commandBuilder.zscanStreaming(channel, key));
    }

    @Override
    public Mono<StreamScanCursor> zscan(ScoredValueStreamingChannel<V> channel, K key, ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.zscanStreaming(channel, key, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> zscan(ScoredValueStreamingChannel<V> channel, K key, ScanCursor scanCursor,
            ScanArgs scanArgs) {
        return createMono(() -> commandBuilder.zscanStreaming(channel, key, scanCursor, scanArgs));
    }

    @Override
    public Mono<StreamScanCursor> zscan(ScoredValueStreamingChannel<V> channel, K key, ScanCursor scanCursor) {
        return createMono(() -> commandBuilder.zscanStreaming(channel, key, scanCursor));
    }

    @Override
    public Mono<Double> zscore(K key, V member) {
        return createMono(() -> commandBuilder.zscore(key, member));
    }

    @Override
    public Flux<V> zunion(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zunion(keys));
    }

    @Override
    public Flux<V> zunion(ZAggregateArgs aggregateArgs, K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zunion(aggregateArgs, keys));
    }

    @Override
    public Flux<ScoredValue<V>> zunionWithScores(K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zunionWithScores(keys));
    }

    @Override
    public Flux<ScoredValue<V>> zunionWithScores(ZAggregateArgs aggregateArgs, K... keys) {
        return createDissolvingFlux(() -> commandBuilder.zunionWithScores(aggregateArgs, keys));
    }

    @Override
    public Mono<Long> zunionstore(K destination, K... keys) {
        return createMono(() -> commandBuilder.zunionstore(destination, keys));
    }

    @Override
    public Mono<Long> zunionstore(K destination, ZStoreArgs zStoreArgs, K... keys) {
        return createMono(() -> commandBuilder.zunionstore(destination, zStoreArgs, keys));
    }

    @Override
    public Mono<List<Map<String, Object>>> clusterLinks() {
        return createMono(commandBuilder::clusterLinks);
    }

    private byte[] encodeFunction(String functionCode) {
        LettuceAssert.notNull(functionCode, "Function code must not be null");
        LettuceAssert.notEmpty(functionCode, "Function code script must not be empty");
        return functionCode.getBytes(getConnection().getOptions().getScriptCharset());
    }

    private byte[] encodeScript(String script) {
        LettuceAssert.notNull(script, "Lua script must not be null");
        LettuceAssert.notEmpty(script, "Lua script must not be empty");
        return script.getBytes(getConnection().getOptions().getScriptCharset());
    }

    // --- Redis Array Commands ---

    @Override
    public Mono<Long> arset(K key, long index, V value) {
        return createMono(() -> arrayCommandBuilder.arset(key, index, value));
    }

    @Override
    public Mono<Long> arset(K key, long index, V... values) {
        return createMono(() -> arrayCommandBuilder.arset(key, index, values));
    }

    @Override
    public Mono<Long> armset(K key, Map<Long, V> indexValueMap) {
        return createMono(() -> arrayCommandBuilder.armset(key, indexValueMap));
    }

    @Override
    public Mono<V> arget(K key, long index) {
        return createMono(() -> arrayCommandBuilder.arget(key, index));
    }

    @Override
    public Flux<Value<V>> armget(K key, long... indices) {
        return createDissolvingFlux(() -> arrayCommandBuilder.armgetValues(key, indices));
    }

    @Override
    public Mono<Long> ardel(K key, long index) {
        return createMono(() -> arrayCommandBuilder.ardel(key, index));
    }

    @Override
    public Mono<Long> ardel(K key, long... indices) {
        return createMono(() -> arrayCommandBuilder.ardel(key, indices));
    }

    @Override
    public Mono<Long> ardelrange(K key, long start, long end) {
        return createMono(() -> arrayCommandBuilder.ardelrange(key, start, end));
    }

    @Override
    public Mono<Long> ardelrange(K key, ArrayIndexRange... ranges) {
        return createMono(() -> arrayCommandBuilder.ardelrange(key, ranges));
    }

    @Override
    public Mono<Long> arlen(K key) {
        return createMono(() -> arrayCommandBuilder.arlen(key));
    }

    @Override
    public Mono<Long> arcount(K key) {
        return createMono(() -> arrayCommandBuilder.arcount(key));
    }

    @Override
    public Flux<Value<V>> argetrange(K key, long start, long end) {
        return createDissolvingFlux(() -> arrayCommandBuilder.argetrangeValues(key, start, end));
    }

    @Override
    public Mono<Long> arnext(K key) {
        return createMono(() -> arrayCommandBuilder.arnext(key));
    }

    @Override
    public Flux<V> arlastitems(K key, long count) {
        return createDissolvingFlux(() -> arrayCommandBuilder.arlastitems(key, count));
    }

    @Override
    public Flux<V> arlastitems(K key, long count, boolean rev) {
        return createDissolvingFlux(() -> arrayCommandBuilder.arlastitems(key, count, rev));
    }

    @Override
    public Flux<IndexedValue<V>> arscan(K key, long start, long end) {
        return createDissolvingFlux(() -> arrayCommandBuilder.arscan(key, start, end));
    }

    @Override
    public Flux<IndexedValue<V>> arscan(K key, long start, long end, long limit) {
        return createDissolvingFlux(() -> arrayCommandBuilder.arscan(key, start, end, limit));
    }

    @Override
    public Flux<Long> argrep(K key, ArGrepArgs grepArgs) {
        return createDissolvingFlux(() -> arrayCommandBuilder.argrep(key, grepArgs));
    }

    @Override
    public Flux<IndexedValue<V>> argrepWithValues(K key, ArGrepArgs grepArgs) {
        return createDissolvingFlux(() -> arrayCommandBuilder.argrepWithValues(key, grepArgs));
    }

    @Override
    public Mono<V> aropAggregate(K key, long start, long end, ArAggregateType operation) {
        return createMono(() -> arrayCommandBuilder.aropAggregate(key, start, end, operation));
    }

    @Override
    public Mono<Long> aropBitwise(K key, long start, long end, ArBitwiseType operation) {
        return createMono(() -> arrayCommandBuilder.aropBitwise(key, start, end, operation));
    }

    @Override
    public Mono<Long> aropCount(K key, long start, long end) {
        return createMono(() -> arrayCommandBuilder.aropCount(key, start, end));
    }

    @Override
    public Mono<Long> aropCount(K key, long start, long end, V matchValue) {
        return createMono(() -> arrayCommandBuilder.aropCount(key, start, end, matchValue));
    }

    @Override
    public Mono<Long> arinsert(K key, V value) {
        return createMono(() -> arrayCommandBuilder.arinsert(key, value));
    }

    @Override
    public Mono<Long> arinsert(K key, V... values) {
        return createMono(() -> arrayCommandBuilder.arinsert(key, values));
    }

    @Override
    public Mono<Long> arring(K key, long size, V value) {
        return createMono(() -> arrayCommandBuilder.arring(key, size, value));
    }

    @Override
    public Mono<Long> arring(K key, long size, V... values) {
        return createMono(() -> arrayCommandBuilder.arring(key, size, values));
    }

    @Override
    public Mono<Long> arseek(K key, long index) {
        return createMono(() -> arrayCommandBuilder.arseek(key, index));
    }

    @Override
    public Mono<ArrayInfo> arinfo(K key) {
        return createMono(() -> arrayCommandBuilder.arinfo(key));
    }

    @Override
    public Mono<ArrayInfoFull> arinfoFull(K key) {
        return createMono(() -> arrayCommandBuilder.arinfoFull(key));
    }

    // --- Redis Bloom Filter Commands ---

    @Override
    public Mono<Boolean> bfAdd(K key, V value) {
        return createMono(() -> bloomFilterCommandBuilder.bfAdd(key, value));
    }

    @Override
    public Mono<Long> bfCard(K key) {
        return createMono(() -> bloomFilterCommandBuilder.bfCard(key));
    }

    @Override
    public Mono<Boolean> bfExists(K key, V value) {
        return createMono(() -> bloomFilterCommandBuilder.bfExists(key, value));
    }

    @Override
    public Mono<BfInfoValue> bfInfo(K key) {
        return createMono(() -> bloomFilterCommandBuilder.bfInfo(key));
    }

    @Override
    public Flux<Value<Boolean>> bfInsert(K key, V value) {
        return createDissolvingFlux(() -> bloomFilterCommandBuilder.bfInsertValues(key, value));
    }

    @Override
    public Flux<Value<Boolean>> bfInsert(K key, BfInsertArgs insertArgs, V value) {
        return createDissolvingFlux(() -> bloomFilterCommandBuilder.bfInsertValues(key, insertArgs, value));
    }

    @Override
    public Flux<Value<Boolean>> bfInsert(K key, V... values) {
        return createDissolvingFlux(() -> bloomFilterCommandBuilder.bfInsertValues(key, values));
    }

    @Override
    public Flux<Value<Boolean>> bfInsert(K key, BfInsertArgs insertArgs, V... values) {
        return createDissolvingFlux(() -> bloomFilterCommandBuilder.bfInsertValues(key, insertArgs, values));
    }

    @Override
    public Mono<String> bfLoadChunk(K key, long iterator, byte[] data) {
        return createMono(() -> bloomFilterCommandBuilder.bfLoadChunk(key, iterator, data));
    }

    @Override
    public Flux<Value<Boolean>> bfMAdd(K key, V... values) {
        return createDissolvingFlux(() -> bloomFilterCommandBuilder.bfMAddValues(key, values));
    }

    @Override
    public Flux<Boolean> bfMExists(K key, V... values) {
        return createDissolvingFlux(() -> bloomFilterCommandBuilder.bfMExists(key, values));
    }

    @Override
    public Mono<String> bfReserve(K key, double errorRate, long capacity) {
        return createMono(() -> bloomFilterCommandBuilder.bfReserve(key, errorRate, capacity));
    }

    @Override
    public Mono<String> bfReserve(K key, double errorRate, long capacity, BfReserveArgs reserveArgs) {
        return createMono(() -> bloomFilterCommandBuilder.bfReserve(key, errorRate, capacity, reserveArgs));
    }

    @Override
    public Mono<ScanDumpValue> bfScanDump(K key, long iterator) {
        return createMono(() -> bloomFilterCommandBuilder.bfScanDump(key, iterator));
    }

    // --- Redis Cuckoo Filter Commands ---

    @Override
    public Mono<String> cfReserve(K key, long capacity) {
        return createMono(() -> cuckooFilterCommandBuilder.cfReserve(key, capacity));
    }

    @Override
    public Mono<String> cfReserve(K key, long capacity, CfReserveArgs args) {
        return createMono(() -> cuckooFilterCommandBuilder.cfReserve(key, capacity, args));
    }

    @Override
    public Mono<Boolean> cfAdd(K key, V value) {
        return createMono(() -> cuckooFilterCommandBuilder.cfAdd(key, value));
    }

    @Override
    public Mono<Boolean> cfAddNx(K key, V value) {
        return createMono(() -> cuckooFilterCommandBuilder.cfAddNx(key, value));
    }

    @Override
    public Flux<Boolean> cfInsert(K key, V value) {
        return createDissolvingFlux(() -> cuckooFilterCommandBuilder.cfInsert(key, value));
    }

    @Override
    public Flux<Boolean> cfInsert(K key, CfInsertArgs args, V value) {
        return createDissolvingFlux(() -> cuckooFilterCommandBuilder.cfInsert(key, args, value));
    }

    @Override
    public Flux<Boolean> cfInsert(K key, V... values) {
        return createDissolvingFlux(() -> cuckooFilterCommandBuilder.cfInsert(key, values));
    }

    @Override
    public Flux<Boolean> cfInsert(K key, CfInsertArgs args, V... values) {
        return createDissolvingFlux(() -> cuckooFilterCommandBuilder.cfInsert(key, args, values));
    }

    @Override
    public Flux<Value<Boolean>> cfInsertNx(K key, V value) {
        return createDissolvingFlux(() -> cuckooFilterCommandBuilder.cfInsertNxValues(key, value));
    }

    @Override
    public Flux<Value<Boolean>> cfInsertNx(K key, CfInsertArgs args, V value) {
        return createDissolvingFlux(() -> cuckooFilterCommandBuilder.cfInsertNxValues(key, args, value));
    }

    @Override
    public Flux<Value<Boolean>> cfInsertNx(K key, V... values) {
        return createDissolvingFlux(() -> cuckooFilterCommandBuilder.cfInsertNxValues(key, values));
    }

    @Override
    public Flux<Value<Boolean>> cfInsertNx(K key, CfInsertArgs args, V... values) {
        return createDissolvingFlux(() -> cuckooFilterCommandBuilder.cfInsertNxValues(key, args, values));
    }

    @Override
    public Mono<Boolean> cfExists(K key, V value) {
        return createMono(() -> cuckooFilterCommandBuilder.cfExists(key, value));
    }

    @Override
    public Flux<Boolean> cfMExists(K key, V... values) {
        return createDissolvingFlux(() -> cuckooFilterCommandBuilder.cfMExists(key, values));
    }

    @Override
    public Mono<Boolean> cfDel(K key, V value) {
        return createMono(() -> cuckooFilterCommandBuilder.cfDel(key, value));
    }

    @Override
    public Mono<Long> cfCount(K key, V value) {
        return createMono(() -> cuckooFilterCommandBuilder.cfCount(key, value));
    }

    @Override
    public Mono<ScanDumpValue> cfScanDump(K key, long cursor) {
        return createMono(() -> cuckooFilterCommandBuilder.cfScanDump(key, cursor));
    }

    @Override
    public Mono<String> cfLoadChunk(K key, long cursor, byte[] data) {
        return createMono(() -> cuckooFilterCommandBuilder.cfLoadChunk(key, cursor, data));
    }

    @Override
    public Mono<CfInfoValue> cfInfo(K key) {
        return createMono(() -> cuckooFilterCommandBuilder.cfInfo(key));
    }

    // --- Redis Top-K Commands ---

    @Override
    public Flux<Value<String>> topKAdd(K key, V value) {
        return createDissolvingFlux(() -> topKCommandBuilder.topKAddValues(key, value));
    }

    @Override
    public Flux<Value<String>> topKAdd(K key, V... values) {
        return createDissolvingFlux(() -> topKCommandBuilder.topKAddValues(key, values));
    }

    @Override
    public Flux<Value<String>> topKIncrBy(K key, V value, long increment) {
        return createDissolvingFlux(() -> topKCommandBuilder.topKIncrByValues(key, value, increment));
    }

    @Override
    public Flux<Value<String>> topKIncrBy(K key, IncrementPair<V>... pairs) {
        return createDissolvingFlux(() -> topKCommandBuilder.topKIncrByValues(key, pairs));
    }

    @Override
    public Mono<TopKInfoValue> topKInfo(K key) {
        return createMono(() -> topKCommandBuilder.topKInfo(key));
    }

    @Override
    public Flux<String> topKList(K key) {
        return createDissolvingFlux(() -> topKCommandBuilder.topKList(key));
    }

    @Override
    public Flux<TopKListValue> topKList(K key, boolean withCount) {
        return createDissolvingFlux(() -> topKCommandBuilder.topKList(key, withCount));
    }

    @Override
    public Flux<Boolean> topKQuery(K key, V value) {
        return createDissolvingFlux(() -> topKCommandBuilder.topKQuery(key, value));
    }

    @Override
    public Flux<Boolean> topKQuery(K key, V... values) {
        return createDissolvingFlux(() -> topKCommandBuilder.topKQuery(key, values));
    }

    @Override
    public Mono<String> topKReserve(K key, long k) {
        return createMono(() -> topKCommandBuilder.topKReserve(key, k));
    }

    @Override
    public Mono<String> topKReserve(K key, long k, TopKReserveArgs args) {
        return createMono(() -> topKCommandBuilder.topKReserve(key, k, args));
    }

    // --- Redis CMS Commands ---

    @Override
    public Flux<Long> cmsIncrBy(K key, IncrementPair<V> pair) {
        return createDissolvingFlux(() -> cmsCommandBuilder.cmsIncrBy(key, pair));
    }

    @Override
    public Flux<Long> cmsIncrBy(K key, IncrementPair<V>... pairs) {
        return createDissolvingFlux(() -> cmsCommandBuilder.cmsIncrBy(key, pairs));
    }

    @Override
    public Mono<CMSInfoValue> cmsInfo(K key) {
        return createMono(() -> cmsCommandBuilder.cmsInfo(key));
    }

    @Override
    public Mono<String> cmsInitByDim(K key, long width, long depth) {
        return createMono(() -> cmsCommandBuilder.cmsInitByDim(key, width, depth));
    }

    @Override
    public Mono<String> cmsInitByDim(K key, long width, long depth, CmsCellSize cellSize) {
        return createMono(() -> cmsCommandBuilder.cmsInitByDim(key, width, depth, cellSize));
    }

    @Override
    public Mono<String> cmsInitByProb(K key, double error, double probability) {
        return createMono(() -> cmsCommandBuilder.cmsInitByProb(key, error, probability));
    }

    @Override
    public Mono<String> cmsInitByProb(K key, double error, double probability, CmsCellSize cellSize) {
        return createMono(() -> cmsCommandBuilder.cmsInitByProb(key, error, probability, cellSize));
    }

    @Override
    public Mono<String> cmsMerge(K destination, K source) {
        return createMono(() -> cmsCommandBuilder.cmsMerge(destination, source));
    }

    @Override
    public Mono<String> cmsMerge(K destination, K... sources) {
        return createMono(() -> cmsCommandBuilder.cmsMerge(destination, sources));
    }

    @Override
    public Mono<String> cmsMerge(K destination, MergePair<K> pair) {
        return createMono(() -> cmsCommandBuilder.cmsMerge(destination, pair));
    }

    @Override
    public Mono<String> cmsMerge(K destination, MergePair<K>... sources) {
        return createMono(() -> cmsCommandBuilder.cmsMerge(destination, sources));
    }

    @Override
    public Flux<Long> cmsQuery(K key, V value) {
        return createDissolvingFlux(() -> cmsCommandBuilder.cmsQuery(key, value));
    }

    @Override
    public Flux<Long> cmsQuery(K key, V... values) {
        return createDissolvingFlux(() -> cmsCommandBuilder.cmsQuery(key, values));
    }

    // --- Redis T-Digest Commands ---

    @Override
    public Mono<String> tdigestAdd(K key, double value) {
        return createMono(() -> tDigestCommandBuilder.tdigestAdd(key, value));
    }

    @Override
    public Mono<String> tdigestAdd(K key, double... values) {
        return createMono(() -> tDigestCommandBuilder.tdigestAdd(key, values));
    }

    @Override
    public Flux<Double> tdigestByRank(K key, long rank) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestByRank(key, rank));
    }

    @Override
    public Flux<Double> tdigestByRank(K key, long... ranks) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestByRank(key, ranks));
    }

    @Override
    public Flux<Double> tdigestByRevRank(K key, long reverseRank) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestByRevRank(key, reverseRank));
    }

    @Override
    public Flux<Double> tdigestByRevRank(K key, long... reverseRanks) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestByRevRank(key, reverseRanks));
    }

    @Override
    public Flux<Double> tdigestCDF(K key, double value) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestCDF(key, value));
    }

    @Override
    public Flux<Double> tdigestCDF(K key, double... values) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestCDF(key, values));
    }

    @Override
    public Mono<String> tdigestCreate(K key) {
        return createMono(() -> tDigestCommandBuilder.tdigestCreate(key));
    }

    @Override
    public Mono<String> tdigestCreate(K key, long compression) {
        return createMono(() -> tDigestCommandBuilder.tdigestCreate(key, compression));
    }

    @Override
    public Mono<TDigestInfoValue> tdigestInfo(K key) {
        return createMono(() -> tDigestCommandBuilder.tdigestInfo(key));
    }

    @Override
    public Mono<Double> tdigestMax(K key) {
        return createMono(() -> tDigestCommandBuilder.tdigestMax(key));
    }

    @Override
    public Mono<String> tdigestMerge(K destination, K sourceKey) {
        return createMono(() -> tDigestCommandBuilder.tdigestMerge(destination, sourceKey));
    }

    @Override
    public Mono<String> tdigestMerge(K destination, K sourceKey, TDigestMergeArgs mergeArgs) {
        return createMono(() -> tDigestCommandBuilder.tdigestMerge(destination, sourceKey, mergeArgs));
    }

    @Override
    public Mono<String> tdigestMerge(K destination, K... sourceKeys) {
        return createMono(() -> tDigestCommandBuilder.tdigestMerge(destination, sourceKeys));
    }

    @Override
    public Mono<String> tdigestMerge(K destination, TDigestMergeArgs mergeArgs, K... sourceKeys) {
        return createMono(() -> tDigestCommandBuilder.tdigestMerge(destination, mergeArgs, sourceKeys));
    }

    @Override
    public Mono<Double> tdigestMin(K key) {
        return createMono(() -> tDigestCommandBuilder.tdigestMin(key));
    }

    @Override
    public Flux<Double> tdigestQuantile(K key, double quantile) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestQuantile(key, quantile));
    }

    @Override
    public Flux<Double> tdigestQuantile(K key, double... quantiles) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestQuantile(key, quantiles));
    }

    @Override
    public Flux<Long> tdigestRank(K key, double value) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestRank(key, value));
    }

    @Override
    public Flux<Long> tdigestRank(K key, double... values) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestRank(key, values));
    }

    @Override
    public Mono<String> tdigestReset(K key) {
        return createMono(() -> tDigestCommandBuilder.tdigestReset(key));
    }

    @Override
    public Flux<Long> tdigestRevRank(K key, double value) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestRevRank(key, value));
    }

    @Override
    public Flux<Long> tdigestRevRank(K key, double... values) {
        return createDissolvingFlux(() -> tDigestCommandBuilder.tdigestRevRank(key, values));
    }

    @Override
    public Mono<Double> tdigestTrimmedMean(K key, double lowCutQuantile, double highCutQuantile) {
        return createMono(() -> tDigestCommandBuilder.tdigestTrimmedMean(key, lowCutQuantile, highCutQuantile));
    }

    @Override
    public Mono<String> tsCreate(K key) {
        return createMono(() -> timeSeriesCommandBuilder.tsCreate(key));
    }

    @Override
    public Mono<String> tsCreate(K key, TsCreateArgs args) {
        return createMono(() -> timeSeriesCommandBuilder.tsCreate(key, args));
    }

    @Override
    public Mono<String> tsAlter(K key, TsAlterArgs args) {
        return createMono(() -> timeSeriesCommandBuilder.tsAlter(key, args));
    }

    @Override
    public Mono<Long> tsDel(K key, Range<Long> range) {
        return createMono(() -> timeSeriesCommandBuilder.tsDel(key, range));
    }

    @Override
    public Mono<TsInfoValue<K>> tsInfo(K key) {
        return createMono(() -> timeSeriesCommandBuilder.tsInfo(key));
    }

    @Override
    public Mono<TsInfoValue<K>> tsInfo(K key, boolean debug) {
        return createMono(() -> timeSeriesCommandBuilder.tsInfo(key, debug));
    }

    @Override
    public Mono<Long> tsAddNow(K key, double value) {
        return createMono(() -> timeSeriesCommandBuilder.tsAddNow(key, value));
    }

    @Override
    public Mono<Long> tsAddNow(K key, double value, TsAddArgs args) {
        return createMono(() -> timeSeriesCommandBuilder.tsAddNow(key, value, args));
    }

    @Override
    public Mono<Long> tsAdd(K key, long timestamp, double value) {
        return createMono(() -> timeSeriesCommandBuilder.tsAdd(key, timestamp, value));
    }

    @Override
    public Mono<Long> tsAdd(K key, long timestamp, double value, TsAddArgs args) {
        return createMono(() -> timeSeriesCommandBuilder.tsAdd(key, timestamp, value, args));
    }

    @Override
    public Flux<Value<Long>> tsMAdd(List<TsMAddValue<K>> samples) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMAddValues(samples));
    }

    @Override
    public Mono<Long> tsIncrBy(K key, double addend) {
        return createMono(() -> timeSeriesCommandBuilder.tsIncrBy(key, addend));
    }

    @Override
    public Mono<Long> tsIncrBy(K key, double addend, TsIncrByArgs args) {
        return createMono(() -> timeSeriesCommandBuilder.tsIncrBy(key, addend, args));
    }

    @Override
    public Mono<Long> tsDecrBy(K key, double subtrahend) {
        return createMono(() -> timeSeriesCommandBuilder.tsDecrBy(key, subtrahend));
    }

    @Override
    public Mono<Long> tsDecrBy(K key, double subtrahend, TsIncrByArgs args) {
        return createMono(() -> timeSeriesCommandBuilder.tsDecrBy(key, subtrahend, args));
    }

    @Override
    public Mono<String> tsCreateRule(K sourceKey, K destKey, TsAggregation aggregation, long bucketDuration) {
        return createMono(() -> timeSeriesCommandBuilder.tsCreateRule(sourceKey, destKey, aggregation, bucketDuration));
    }

    @Override
    public Mono<String> tsCreateRule(K sourceKey, K destKey, TsAggregation aggregation, long bucketDuration,
            long alignTimestamp) {
        return createMono(
                () -> timeSeriesCommandBuilder.tsCreateRule(sourceKey, destKey, aggregation, bucketDuration, alignTimestamp));
    }

    @Override
    public Mono<String> tsDeleteRule(K sourceKey, K destKey) {
        return createMono(() -> timeSeriesCommandBuilder.tsDeleteRule(sourceKey, destKey));
    }

    @Override
    public Mono<TsSample> tsGet(K key) {
        return createMono(() -> timeSeriesCommandBuilder.tsGet(key));
    }

    @Override
    public Mono<TsSample> tsGet(K key, boolean latest) {
        return createMono(() -> timeSeriesCommandBuilder.tsGet(key, latest));
    }

    @Override
    public Flux<TsSample> tsRange(K key, Range<Long> range) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsRange(key, range));
    }

    @Override
    public Flux<TsSample> tsRange(K key, Range<Long> range, TsRangeArgs args) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsRange(key, range, args));
    }

    @Override
    public Flux<TsSample> tsRevRange(K key, Range<Long> range) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsRevRange(key, range));
    }

    @Override
    public Flux<TsSample> tsRevRange(K key, Range<Long> range, TsRangeArgs args) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsRevRange(key, range, args));
    }

    @Override
    public Flux<TsSample> tsRead(K key, TsReadOffset offset) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsRead(key, offset));
    }

    @Override
    public Flux<TsSample> tsRead(K key, TsReadOffset offset, TsReadArgs args) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsRead(key, offset, args));
    }

    @Override
    public Flux<TsMGetValue<K>> tsMGet(TsFilter filter) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMGet(filter));
    }

    @Override
    public Flux<TsMGetValue<K>> tsMGet(TsFilter... filters) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMGet(filters));
    }

    @Override
    public Flux<TsMGetValue<K>> tsMGet(TsMGetArgs args, TsFilter filter) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMGet(args, filter));
    }

    @Override
    public Flux<TsMGetValue<K>> tsMGet(TsMGetArgs args, TsFilter... filters) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMGet(args, filters));
    }

    @Override
    public Flux<K> tsQueryIndex(TsFilter filter) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsQueryIndex(filter));
    }

    @Override
    public Flux<K> tsQueryIndex(TsFilter... filters) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsQueryIndex(filters));
    }

    @Override
    public Flux<TsSeries<K>> tsMRange(Range<Long> range, TsFilter filter) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMRange(range, filter));
    }

    @Override
    public Flux<TsSeries<K>> tsMRange(Range<Long> range, TsFilter... filters) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMRange(range, filters));
    }

    @Override
    public Flux<TsSeries<K>> tsMRange(Range<Long> range, TsMRangeArgs args, TsFilter filter) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMRange(range, args, filter));
    }

    @Override
    public Flux<TsSeries<K>> tsMRange(Range<Long> range, TsMRangeArgs args, TsFilter... filters) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMRange(range, args, filters));
    }

    @Override
    public Flux<TsSeries<K>> tsMRevRange(Range<Long> range, TsFilter filter) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMRevRange(range, filter));
    }

    @Override
    public Flux<TsSeries<K>> tsMRevRange(Range<Long> range, TsFilter... filters) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMRevRange(range, filters));
    }

    @Override
    public Flux<TsSeries<K>> tsMRevRange(Range<Long> range, TsMRangeArgs args, TsFilter filter) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMRevRange(range, args, filter));
    }

    @Override
    public Flux<TsSeries<K>> tsMRevRange(Range<Long> range, TsMRangeArgs args, TsFilter... filters) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsMRevRange(range, args, filters));
    }

    @Override
    public Flux<String> tsQueryLabels() {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsQueryLabels());
    }

    @Override
    public Flux<String> tsQueryLabels(TsFilter filter) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsQueryLabels(filter));
    }

    @Override
    public Flux<String> tsQueryLabels(TsFilter... filters) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsQueryLabels(filters));
    }

    @Override
    public Flux<String> tsQueryLabelValues(String label) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsQueryLabelValues(label));
    }

    @Override
    public Flux<String> tsQueryLabelValues(String label, TsFilter filter) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsQueryLabelValues(label, filter));
    }

    @Override
    public Flux<String> tsQueryLabelValues(String label, TsFilter... filters) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsQueryLabelValues(label, filters));
    }

    @Override
    public Flux<TsNRangeRow> tsNRange(List<K> keys, Range<Long> range) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsNRange(keys, range));
    }

    @Override
    public Flux<TsNRangeRow> tsNRange(List<K> keys, Range<Long> range, TsNRangeArgs args) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsNRange(keys, range, args));
    }

    @Override
    public Flux<TsNRangeRow> tsNRange(K key1, K key2, Range<Long> range) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsNRange(key1, key2, range));
    }

    @Override
    public Flux<TsNRangeRow> tsNRange(K key1, K key2, Range<Long> range, TsNRangeArgs args) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsNRange(key1, key2, range, args));
    }

    @Override
    public Flux<TsNRangeRow> tsNRevRange(List<K> keys, Range<Long> range) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsNRevRange(keys, range));
    }

    @Override
    public Flux<TsNRangeRow> tsNRevRange(List<K> keys, Range<Long> range, TsNRangeArgs args) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsNRevRange(keys, range, args));
    }

    @Override
    public Flux<TsNRangeRow> tsNRevRange(K key1, K key2, Range<Long> range) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsNRevRange(key1, key2, range));
    }

    @Override
    public Flux<TsNRangeRow> tsNRevRange(K key1, K key2, Range<Long> range, TsNRangeArgs args) {
        return createDissolvingFlux(() -> timeSeriesCommandBuilder.tsNRevRange(key1, key2, range, args));
    }

    @Override
    public Flux<Long> sexpire(K key, long seconds, V... members) {
        return createDissolvingFlux(() -> commandBuilder.sexpire(key, seconds, null, members));
    }

    @Override
    public Mono<Long> sexpire(K key, long seconds, V member) {
        return createMono(() -> commandBuilder.sexpire(key, seconds, null, member));
    }

    @Override
    public Flux<Long> sexpire(K key, long seconds, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(expireArgs, "ExpireArgs must not be null");
        return createDissolvingFlux(() -> commandBuilder.sexpire(key, seconds, expireArgs, members));
    }

    @Override
    public Mono<Long> sexpire(K key, long seconds, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(expireArgs, "ExpireArgs must not be null");
        return createMono(() -> commandBuilder.sexpire(key, seconds, expireArgs, member));
    }

    @Override
    public Flux<Long> sexpire(K key, Duration seconds, V... members) {
        LettuceAssert.notNull(seconds, "Timeout must not be null");
        return sexpire(key, seconds.toMillis() / 1000, members);
    }

    @Override
    public Mono<Long> sexpire(K key, Duration seconds, V member) {
        LettuceAssert.notNull(seconds, "Timeout must not be null");
        return sexpire(key, seconds.toMillis() / 1000, member);
    }

    @Override
    public Flux<Long> sexpire(K key, Duration seconds, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(seconds, "Timeout must not be null");
        return sexpire(key, seconds.toMillis() / 1000, expireArgs, members);
    }

    @Override
    public Mono<Long> sexpire(K key, Duration seconds, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(seconds, "Timeout must not be null");
        return sexpire(key, seconds.toMillis() / 1000, expireArgs, member);
    }

    @Override
    public Flux<Long> spexpire(K key, long milliseconds, V... members) {
        return createDissolvingFlux(() -> commandBuilder.spexpire(key, milliseconds, null, members));
    }

    @Override
    public Mono<Long> spexpire(K key, long milliseconds, V member) {
        return createMono(() -> commandBuilder.spexpire(key, milliseconds, null, member));
    }

    @Override
    public Flux<Long> spexpire(K key, long milliseconds, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(expireArgs, "ExpireArgs must not be null");
        return createDissolvingFlux(() -> commandBuilder.spexpire(key, milliseconds, expireArgs, members));
    }

    @Override
    public Mono<Long> spexpire(K key, long milliseconds, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(expireArgs, "ExpireArgs must not be null");
        return createMono(() -> commandBuilder.spexpire(key, milliseconds, expireArgs, member));
    }

    @Override
    public Flux<Long> spexpire(K key, Duration milliseconds, V... members) {
        LettuceAssert.notNull(milliseconds, "Timeout must not be null");
        return spexpire(key, milliseconds.toMillis(), members);
    }

    @Override
    public Mono<Long> spexpire(K key, Duration milliseconds, V member) {
        LettuceAssert.notNull(milliseconds, "Timeout must not be null");
        return spexpire(key, milliseconds.toMillis(), member);
    }

    @Override
    public Flux<Long> spexpire(K key, Duration milliseconds, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(milliseconds, "Timeout must not be null");
        return spexpire(key, milliseconds.toMillis(), expireArgs, members);
    }

    @Override
    public Mono<Long> spexpire(K key, Duration milliseconds, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(milliseconds, "Timeout must not be null");
        return spexpire(key, milliseconds.toMillis(), expireArgs, member);
    }

    @Override
    public Flux<Long> sexpireat(K key, long timestamp, V... members) {
        return createDissolvingFlux(() -> commandBuilder.sexpireat(key, timestamp, null, members));
    }

    @Override
    public Mono<Long> sexpireat(K key, long timestamp, V member) {
        return createMono(() -> commandBuilder.sexpireat(key, timestamp, null, member));
    }

    @Override
    public Flux<Long> sexpireat(K key, long timestamp, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(expireArgs, "ExpireArgs must not be null");
        return createDissolvingFlux(() -> commandBuilder.sexpireat(key, timestamp, expireArgs, members));
    }

    @Override
    public Mono<Long> sexpireat(K key, long timestamp, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(expireArgs, "ExpireArgs must not be null");
        return createMono(() -> commandBuilder.sexpireat(key, timestamp, expireArgs, member));
    }

    @Override
    public Flux<Long> sexpireat(K key, Date timestamp, V... members) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return sexpireat(key, timestamp.getTime() / 1000, members);
    }

    @Override
    public Mono<Long> sexpireat(K key, Date timestamp, V member) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return sexpireat(key, timestamp.getTime() / 1000, member);
    }

    @Override
    public Flux<Long> sexpireat(K key, Date timestamp, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return sexpireat(key, timestamp.getTime() / 1000, expireArgs, members);
    }

    @Override
    public Mono<Long> sexpireat(K key, Date timestamp, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return sexpireat(key, timestamp.getTime() / 1000, expireArgs, member);
    }

    @Override
    public Flux<Long> sexpireat(K key, Instant timestamp, V... members) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return sexpireat(key, timestamp.toEpochMilli() / 1000, members);
    }

    @Override
    public Mono<Long> sexpireat(K key, Instant timestamp, V member) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return sexpireat(key, timestamp.toEpochMilli() / 1000, member);
    }

    @Override
    public Flux<Long> sexpireat(K key, Instant timestamp, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return sexpireat(key, timestamp.toEpochMilli() / 1000, expireArgs, members);
    }

    @Override
    public Mono<Long> sexpireat(K key, Instant timestamp, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return sexpireat(key, timestamp.toEpochMilli() / 1000, expireArgs, member);
    }

    @Override
    public Flux<Long> spexpireat(K key, long timestamp, V... members) {
        return createDissolvingFlux(() -> commandBuilder.spexpireat(key, timestamp, null, members));
    }

    @Override
    public Mono<Long> spexpireat(K key, long timestamp, V member) {
        return createMono(() -> commandBuilder.spexpireat(key, timestamp, null, member));
    }

    @Override
    public Flux<Long> spexpireat(K key, long timestamp, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(expireArgs, "ExpireArgs must not be null");
        return createDissolvingFlux(() -> commandBuilder.spexpireat(key, timestamp, expireArgs, members));
    }

    @Override
    public Mono<Long> spexpireat(K key, long timestamp, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(expireArgs, "ExpireArgs must not be null");
        return createMono(() -> commandBuilder.spexpireat(key, timestamp, expireArgs, member));
    }

    @Override
    public Flux<Long> spexpireat(K key, Date timestamp, V... members) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return spexpireat(key, timestamp.getTime(), members);
    }

    @Override
    public Mono<Long> spexpireat(K key, Date timestamp, V member) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return spexpireat(key, timestamp.getTime(), member);
    }

    @Override
    public Flux<Long> spexpireat(K key, Date timestamp, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return spexpireat(key, timestamp.getTime(), expireArgs, members);
    }

    @Override
    public Mono<Long> spexpireat(K key, Date timestamp, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return spexpireat(key, timestamp.getTime(), expireArgs, member);
    }

    @Override
    public Flux<Long> spexpireat(K key, Instant timestamp, V... members) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return spexpireat(key, timestamp.toEpochMilli(), members);
    }

    @Override
    public Mono<Long> spexpireat(K key, Instant timestamp, V member) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return spexpireat(key, timestamp.toEpochMilli(), member);
    }

    @Override
    public Flux<Long> spexpireat(K key, Instant timestamp, ExpireArgs expireArgs, V... members) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return spexpireat(key, timestamp.toEpochMilli(), expireArgs, members);
    }

    @Override
    public Mono<Long> spexpireat(K key, Instant timestamp, ExpireArgs expireArgs, V member) {
        LettuceAssert.notNull(timestamp, "Timestamp must not be null");
        return spexpireat(key, timestamp.toEpochMilli(), expireArgs, member);
    }

    @Override
    public Flux<Long> sttl(K key, V... members) {
        return createDissolvingFlux(() -> commandBuilder.sttl(key, members));
    }

    @Override
    public Mono<Long> sttl(K key, V member) {
        return createMono(() -> commandBuilder.sttl(key, member));
    }

    @Override
    public Flux<Long> spttl(K key, V... members) {
        return createDissolvingFlux(() -> commandBuilder.spttl(key, members));
    }

    @Override
    public Mono<Long> spttl(K key, V member) {
        return createMono(() -> commandBuilder.spttl(key, member));
    }

    @Override
    public Flux<Long> sexpiretime(K key, V... members) {
        return createDissolvingFlux(() -> commandBuilder.sexpiretime(key, members));
    }

    @Override
    public Mono<Long> sexpiretime(K key, V member) {
        return createMono(() -> commandBuilder.sexpiretime(key, member));
    }

    @Override
    public Flux<Long> spexpiretime(K key, V... members) {
        return createDissolvingFlux(() -> commandBuilder.spexpiretime(key, members));
    }

    @Override
    public Mono<Long> spexpiretime(K key, V member) {
        return createMono(() -> commandBuilder.spexpiretime(key, member));
    }

    @Override
    public Flux<Long> spersist(K key, V... members) {
        return createDissolvingFlux(() -> commandBuilder.spersist(key, members));
    }

    @Override
    public Mono<Long> spersist(K key, V member) {
        return createMono(() -> commandBuilder.spersist(key, member));
    }

    @Override
    public Mono<Long> saddex(K key, V... members) {
        return createMono(() -> commandBuilder.saddex(key, members));
    }

    @Override
    public Mono<Long> saddex(K key, V member) {
        return createMono(() -> commandBuilder.saddex(key, member));
    }

    @Override
    public Mono<Long> saddex(K key, SAddExArgs sAddExArgs, V... members) {
        LettuceAssert.notNull(sAddExArgs, "SAddExArgs must not be null");
        return createMono(() -> commandBuilder.saddex(key, sAddExArgs, members));
    }

    @Override
    public Mono<Long> saddex(K key, SAddExArgs sAddExArgs, V member) {
        LettuceAssert.notNull(sAddExArgs, "SAddExArgs must not be null");
        return createMono(() -> commandBuilder.saddex(key, sAddExArgs, member));
    }

}
