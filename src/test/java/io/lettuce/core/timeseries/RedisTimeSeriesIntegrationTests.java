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
import static org.assertj.core.api.Assertions.entry;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.RedisURI;
import io.lettuce.core.Range;
import io.lettuce.core.Range.Boundary;
import io.lettuce.core.TransactionResult;
import io.lettuce.core.api.StatefulConnection;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.async.RedisTimeSeriesAsyncCommands;
import io.lettuce.core.api.sync.RedisCommands;
import io.lettuce.core.api.sync.RedisTimeSeriesCommands;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.output.NestedMultiOutput;
import io.lettuce.core.protocol.CommandArgs;
import io.lettuce.core.protocol.ProtocolKeyword;
import io.lettuce.core.timeseries.arguments.TsAddArgs;
import io.lettuce.core.timeseries.arguments.TsAlterArgs;
import io.lettuce.core.timeseries.arguments.TsCreateArgs;
import io.lettuce.core.timeseries.arguments.TsIncrByArgs;
import io.lettuce.core.timeseries.arguments.TsMGetArgs;
import io.lettuce.core.timeseries.arguments.TsMRangeArgs;
import io.lettuce.core.timeseries.arguments.TsNRangeArgs;
import io.lettuce.core.timeseries.arguments.TsRangeArgs;
import io.lettuce.core.timeseries.arguments.TsReadArgs;
import io.lettuce.test.LettuceExtension;
import io.lettuce.test.condition.EnabledOnCommand;
import io.lettuce.test.condition.RedisConditions;
import io.lettuce.test.resource.TestClientResources;
import io.lettuce.test.settings.TestSettings;

/**
 * Integration tests for {@link RedisTimeSeriesCommands}: the series lifecycle commands (TS.CREATE, TS.ALTER, TS.DEL, TS.INFO),
 * the write commands (TS.ADD, TS.MADD, TS.INCRBY, TS.DECRBY), the compaction rule commands (TS.CREATERULE, TS.DELETERULE) and
 * the single-key reads (TS.GET, TS.RANGE, TS.REVRANGE, TS.READ), the label-index reads (TS.MGET, TS.MRANGE, TS.MREVRANGE,
 * TS.QUERYINDEX, TS.QUERYLABELS) and the multi-key reads (TS.NRANGE, TS.NREVRANGE). The subclasses run the same tests on RESP2,
 * through the reactive API and over Redis Cluster.
 * <p>
 * Tests written before the read commands existed read stored samples back with a raw {@code TS.RANGE key - +} sent through
 * {@code dispatch} ({@link #storedSamples(String)}).
 *
 * @author Aleksandar Todorov
 */
@Tag(INTEGRATION_TEST)
@ExtendWith(LettuceExtension.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledOnCommand("TS.ADD")
public class RedisTimeSeriesIntegrationTests {

    protected static final String KEY = "{ts}:k";

    protected static final String MISSING = "{ts}:missing";

    protected static final String F1 = "{ts}:f1";

    protected static final String F2 = "{ts}:f2";

    protected static final String SRC = "{ts}:src";

    protected static final String DST = "{ts}:dst";

    private static final ProtocolKeyword RAW_TS_RANGE = new ProtocolKeyword() {

        private final byte[] bytes = "TS.RANGE".getBytes(StandardCharsets.US_ASCII);

        @Override
        public byte[] getBytes() {
            return bytes;
        }

        @Override
        public String toString() {
            return "TS.RANGE";
        }

    };

    protected final RedisCommands<String, String> redis;

    /**
     * The test method name, used as the value of the isolation label {@code t}.
     */
    protected String testName;

    @Inject
    protected RedisTimeSeriesIntegrationTests(RedisCommands<String, String> redis) {
        this.redis = redis;
    }

    @BeforeEach
    void setUp(TestInfo testInfo) {
        this.testName = testInfo.getTestMethod().map(m -> m.getName()).orElse("unknown");
        redis.flushall();
    }

    protected static Map<String, String> labels(String... pairs) {
        Map<String, String> labels = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            labels.put(pairs[i], pairs[i + 1]);
        }
        return labels;
    }

    /**
     * Fixture F1 labels {@code t=<test>, sensor=temp, area=north}.
     */
    protected Map<String, String> f1Labels() {
        return labels("t", testName, "sensor", "temp", "area", "north");
    }

    /**
     * Fixture F1 {@code simpleSeries}: {@code {ts}:f1} with labels {@code t=<test>, sensor=temp, area=north} and samples (1000,
     * 1.0), (2000, 2.0), (3000, 3.0).
     */
    protected void simpleSeries() {
        redis.tsCreate(F1, new TsCreateArgs().labels(f1Labels()));
        redis.tsAdd(F1, 1000L, 1.0);
        redis.tsAdd(F1, 2000L, 2.0);
        redis.tsAdd(F1, 3000L, 3.0);
    }

    /**
     * Fixture F2 {@code statsSeries}: {@code {ts}:f2} with label {@code t=<test>} and values 2, 4, 4, 4, 5, 5, 7, 9 at
     * timestamps 1000, 2000, …, 8000.
     */
    protected void statsSeries() {
        redis.tsCreate(F2, new TsCreateArgs().label("t", testName));
        double[] values = { 2, 4, 4, 4, 5, 5, 7, 9 };
        for (int i = 0; i < values.length; i++) {
            redis.tsAdd(F2, (i + 1) * 1000L, values[i]);
        }
    }

    /**
     * Fixture F4 {@code compactionPair}: source {@code {ts}:src} and destination {@code {ts}:dst}, rule AVG with bucket 1000,
     * then the source samples (1000, 10), (1500, 20), (2000, 30). The closed bucket 1000 on the destination is 15; the open
     * bucket 2000 (30) is not written yet.
     */
    protected void compactionPair() {
        redis.tsCreate(SRC, new TsCreateArgs().label("t", testName));
        redis.tsCreate(DST, new TsCreateArgs().label("t", testName));
        assertThat(redis.tsCreateRule(SRC, DST, TsAggregationType.AVG, 1000)).isEqualTo("OK");
        redis.tsAdd(SRC, 1000L, 10.0);
        redis.tsAdd(SRC, 1500L, 20.0);
        redis.tsAdd(SRC, 2000L, 30.0);
    }

    /**
     * Send TS.MADD. The reactive subclass overrides this to unwrap {@code Value<Long>} into nullable elements.
     */
    protected List<Long> madd(List<TsMAddValue<String>> samples) {
        return redis.tsMAdd(samples);
    }

    @SafeVarargs
    protected final List<Long> madd(TsMAddValue<String>... samples) {
        return madd(Arrays.asList(samples));
    }

    /**
     * Read every stored sample of {@code key} with a raw {@code TS.RANGE key - +}, in timestamp order. The values come as RESP2
     * simple strings or RESP3 doubles and are normalized to {@link Double}.
     */
    protected Map<Long, Double> storedSamples(String key) {

        CommandArgs<String, String> args = new CommandArgs<>(StringCodec.UTF8).addKey(key).add("-").add("+");
        List<Object> reply = redis.dispatch(RAW_TS_RANGE, new NestedMultiOutput<>(StringCodec.UTF8), args);

        Map<Long, Double> samples = new LinkedHashMap<>();
        for (Object row : reply) {
            List<?> sample = (List<?>) row;
            Object value = sample.get(1);
            samples.put((Long) sample.get(0),
                    value instanceof Double ? (Double) value : Double.valueOf(Double.parseDouble(value.toString())));
        }
        return samples;
    }

    protected static Map<Long, Double> samples(Object... pairs) {
        Map<Long, Double> samples = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            samples.put(((Number) pairs[i]).longValue(), ((Number) pairs[i + 1]).doubleValue());
        }
        return samples;
    }

    /**
     * Whether {@code TS.MGET} returns a stored NaN unchanged. The cluster tests override this: on Redis 8.6, a cluster node
     * that reads the sample from another shard returns 0 instead of NaN in RESP3. Redis 8.8 returns NaN from every node.
     */
    protected boolean mgetReturnsNaN() {
        return true;
    }

    protected void assumeVersion(String version) {
        assumeTrue(RedisConditions.of(redis).hasVersionGreaterOrEqualsTo(version), "Requires Redis " + version);
    }

    // --- TS.CREATE ---------------------------------------------------------------------------------------------------

    /**
     * Scenario B01: CREATE with empty arguments behaves like CREATE without arguments.
     */
    @Test
    void createWithEmptyArgs() {

        assertThat(redis.tsCreate(KEY, new TsCreateArgs())).isEqualTo("OK");

        TsInfoValue<String> info = redis.tsInfo(KEY);
        assertThat(info.getChunkType()).isSameAs(TsEncodingType.COMPRESSED);
        assertThat(info.getDuplicatePolicy()).isSameAs(TsDuplicatePolicyType.BLOCK);
        assertThat(info.getChunkSize()).isEqualTo(4096);
        assertThat(info.getLabels()).isEmpty();
    }

    /**
     * Scenario B02: CREATE with every option, then INFO: every field round-trips.
     */
    @Test
    void createWithEveryOption() {

        TsCreateArgs args = new TsCreateArgs().retention(5000).encoding(TsEncodingType.UNCOMPRESSED).chunkSize(128)
                .duplicatePolicy(TsDuplicatePolicyType.LAST).ignore(10, 0.5).labels(f1Labels());

        assertThat(redis.tsCreate(KEY, args)).isEqualTo("OK");

        TsInfoValue<String> info = redis.tsInfo(KEY);

        assertThat(info.getTotalSamples()).isEqualTo(0);
        assertThat(info.getRetentionTime()).isEqualTo(5000);
        assertThat(info.getChunkType()).isSameAs(TsEncodingType.UNCOMPRESSED);
        assertThat(info.getChunkSize()).isEqualTo(128);
        assertThat(info.getDuplicatePolicy()).isSameAs(TsDuplicatePolicyType.LAST);
        assertThat(info.getIgnoreMaxTimeDiff()).isEqualTo(10L);
        assertThat(info.getIgnoreMaxValDiff()).isEqualTo(0.5);
        assertThat(info.getLabels()).containsExactlyEntriesOf(f1Labels());
        assertThat(info.getRules()).isEmpty();
        assertThat(info.getSourceKey()).isNull();
    }

    /**
     * Scenario B02: each duplicate policy round-trips through CREATE and INFO.
     */
    @Test
    void createWithEachDuplicatePolicy() {

        for (TsDuplicatePolicyType policy : TsDuplicatePolicyType.values()) {
            String key = "{ts}:policy:" + policy.name();
            redis.tsCreate(key, new TsCreateArgs().duplicatePolicy(policy).label("t", testName));
            assertThat(redis.tsInfo(key).getDuplicatePolicy()).as(policy.name()).isSameAs(policy);
        }
    }

    /**
     * Scenario B04 (CREATE): with every option set, INFO labels are exactly the given ones; no option token is stored as a
     * label.
     */
    @Test
    void createStoresLabelsExactly() {

        Map<String, String> labels = labels("t", testName, "sensor", "temp", "area", "north");
        TsCreateArgs args = new TsCreateArgs().labels(labels).ignore(11, 12).duplicatePolicy(TsDuplicatePolicyType.FIRST)
                .encoding(TsEncodingType.UNCOMPRESSED).chunkSize(256).retention(1000);

        redis.tsCreate(KEY, args);

        TsInfoValue<String> info = redis.tsInfo(KEY);
        assertThat(info.getLabels()).containsExactlyEntriesOf(labels);
        assertThat(info.getLabels()).doesNotContainKeys("IGNORE", "UNCOMPRESSED", "DUPLICATE_POLICY", "ENCODING", "CHUNK_SIZE",
                "RETENTION", "FIRST");
        assertThat(info.getDuplicatePolicy()).isSameAs(TsDuplicatePolicyType.FIRST);
        assertThat(info.getChunkType()).isSameAs(TsEncodingType.UNCOMPRESSED);
        assertThat(info.getIgnoreMaxTimeDiff()).isEqualTo(11L);
        assertThat(info.getIgnoreMaxValDiff()).isEqualTo(12.0);
    }

    /**
     * Scenario B04 (CREATE): non-ASCII label names and values are stored and returned exactly (UTF-8).
     */
    @Test
    void createStoresUtf8Labels() {

        Map<String, String> labels = labels("t", testName, "température", "°C", "город", "Москва");
        redis.tsCreate(KEY, new TsCreateArgs().labels(labels));

        assertThat(redis.tsInfo(KEY).getLabels()).containsExactlyEntriesOf(labels);
    }

    /**
     * Scenario B04 (CREATE): an empty label map creates a series without labels.
     */
    @Test
    void createWithEmptyLabels() {

        redis.tsCreate(KEY, new TsCreateArgs().labels(Collections.emptyMap()));

        assertThat(redis.tsInfo(KEY).getLabels()).isEmpty();
    }

    // --- TS.ALTER ----------------------------------------------------------------------------------------------------

    /**
     * Scenario B05: ALTER with an empty label map removes all labels.
     */
    @Test
    void alterWithEmptyLabelsRemovesAllLabels() {

        redis.tsCreate(KEY, new TsCreateArgs().labels(f1Labels()));

        assertThat(redis.tsAlter(KEY, new TsAlterArgs().labels(Collections.emptyMap()))).isEqualTo("OK");

        assertThat(redis.tsInfo(KEY).getLabels()).isEmpty();
    }

    /**
     * Scenario B06: ALTER retention, chunk size, duplicate policy and IGNORE updates the INFO fields; other fields are kept.
     */
    @Test
    void alterOptions() {

        redis.tsCreate(KEY, new TsCreateArgs().encoding(TsEncodingType.UNCOMPRESSED).labels(f1Labels()));

        TsAlterArgs args = new TsAlterArgs().retention(60000).chunkSize(256).duplicatePolicy(TsDuplicatePolicyType.MAX)
                .ignore(3, 4.5);
        assertThat(redis.tsAlter(KEY, args)).isEqualTo("OK");

        TsInfoValue<String> info = redis.tsInfo(KEY);
        assertThat(info.getRetentionTime()).isEqualTo(60000);
        assertThat(info.getChunkSize()).isEqualTo(256);
        assertThat(info.getDuplicatePolicy()).isSameAs(TsDuplicatePolicyType.MAX);
        assertThat(info.getIgnoreMaxTimeDiff()).isEqualTo(3L);
        assertThat(info.getIgnoreMaxValDiff()).isEqualTo(4.5);
        assertThat(info.getChunkType()).isSameAs(TsEncodingType.UNCOMPRESSED);
        assertThat(info.getLabels()).containsExactlyEntriesOf(f1Labels());
    }

    /**
     * Scenario B06: ALTER of a single option changes only that option.
     */
    @Test
    void alterSingleOption() {

        redis.tsCreate(KEY,
                new TsCreateArgs().retention(5000).duplicatePolicy(TsDuplicatePolicyType.LAST).label("t", testName));

        redis.tsAlter(KEY, TsAlterArgs.Builder.duplicatePolicy(TsDuplicatePolicyType.SUM));

        TsInfoValue<String> info = redis.tsInfo(KEY);
        assertThat(info.getDuplicatePolicy()).isSameAs(TsDuplicatePolicyType.SUM);
        assertThat(info.getRetentionTime()).isEqualTo(5000);
        assertThat(info.getChunkSize()).isEqualTo(4096);
    }

    // --- TS.INFO -----------------------------------------------------------------------------------------------------

    /**
     * Scenario G01: INFO full model of a series without samples.
     */
    @Test
    void infoFullModel() {

        redis.tsCreate(KEY, new TsCreateArgs().retention(3000).encoding(TsEncodingType.COMPRESSED).chunkSize(1024)
                .duplicatePolicy(TsDuplicatePolicyType.MIN).ignore(5, 1.5).labels(f1Labels()));

        TsInfoValue<String> info = redis.tsInfo(KEY);

        assertThat(info.getTotalSamples()).isEqualTo(0);
        assertThat(info.getMemoryUsage()).isGreaterThan(0);
        assertThat(info.getFirstTimestamp()).isEqualTo(0);
        assertThat(info.getLastTimestamp()).isEqualTo(0);
        assertThat(info.getRetentionTime()).isEqualTo(3000);
        assertThat(info.getChunkCount()).isEqualTo(1);
        assertThat(info.getChunkSize()).isEqualTo(1024);
        assertThat(info.getChunkType()).isSameAs(TsEncodingType.COMPRESSED);
        assertThat(info.getDuplicatePolicy()).isSameAs(TsDuplicatePolicyType.MIN);
        assertThat(info.getLabels()).containsExactlyEntriesOf(f1Labels());
        assertThat(info.getSourceKey()).isNull();
        assertThat(info.getRules()).isEmpty();
        assertThat(info.getIgnoreMaxTimeDiff()).isEqualTo(5L);
        assertThat(info.getIgnoreMaxValDiff()).isEqualTo(1.5);
        assertThat(info.getKeySelfName()).isNull();
        assertThat(info.getChunks()).isNull();
    }

    /**
     * Scenario G02: {@code keySelfName} and the chunks are populated only with {@code debug = true}.
     */
    @Test
    void infoDebug() {

        redis.tsCreate(KEY, new TsCreateArgs().labels(f1Labels()));

        TsInfoValue<String> debug = redis.tsInfo(KEY, true);

        assertThat(debug.getKeySelfName()).isEqualTo(KEY);
        assertThat(debug.getChunks()).hasSize((int) debug.getChunkCount());
        TsInfoValue.Chunk chunk = debug.getChunks().get(0);
        assertThat(chunk.getSize()).isGreaterThan(0).isEqualTo(debug.getChunkSize());
        assertThat(chunk.getSamples()).isEqualTo(0);
        assertThat(chunk.getBytesPerSample()).isEqualTo(0.0);
        assertThat(debug.getLabels()).containsExactlyEntriesOf(f1Labels());

        TsInfoValue<String> plain = redis.tsInfo(KEY, false);
        assertThat(plain.getKeySelfName()).isNull();
        assertThat(plain.getChunks()).isNull();
        assertThat(plain.getLabels()).containsExactlyEntriesOf(f1Labels());
        assertThat(plain.getChunkSize()).isEqualTo(debug.getChunkSize());
    }

    /**
     * Scenario G02: DEBUG on an uncompressed series with a custom chunk size.
     */
    @Test
    void infoDebugUncompressed() {

        redis.tsCreate(KEY, new TsCreateArgs().encoding(TsEncodingType.UNCOMPRESSED).chunkSize(128).label("t", testName));

        TsInfoValue<String> debug = redis.tsInfo(KEY, true);

        assertThat(debug.getKeySelfName()).isEqualTo(KEY);
        assertThat(debug.getChunks()).hasSize(1);
        assertThat(debug.getChunks().get(0).getSize()).isEqualTo(128);
    }

    /**
     * Scenario G07: {@code getRawInfo()} contains every top-level field the server sent.
     */
    @Test
    void infoRawInfo() {

        redis.tsCreate(KEY, new TsCreateArgs().labels(f1Labels()));

        String[] fields = { "totalSamples", "memoryUsage", "firstTimestamp", "lastTimestamp", "retentionTime", "chunkCount",
                "chunkSize", "chunkType", "duplicatePolicy", "labels", "sourceKey", "rules", "ignoreMaxTimeDiff",
                "ignoreMaxValDiff" };

        assertThat(redis.tsInfo(KEY).getRawInfo()).containsKeys(fields);
        assertThat(redis.tsInfo(KEY, true).getRawInfo()).containsKeys(fields).containsKeys("keySelfName", "Chunks");
        assertThat(redis.tsInfo(KEY).getRawInfo()).doesNotContainKeys("keySelfName", "Chunks");
    }

    // --- TS.ADD ------------------------------------------------------------------------------------------------------

    /**
     * Scenario B04 (ADD): a series created by ADD with every option has exactly the given labels; no option token is stored as
     * a label.
     */
    @Test
    void addStoresLabelsExactly() {

        Map<String, String> labels = labels("sensor", "temp", "area", "north");
        TsAddArgs args = new TsAddArgs().labels(labels).ignore(11, 12).onDuplicate(TsDuplicatePolicyType.MAX)
                .duplicatePolicy(TsDuplicatePolicyType.FIRST).encoding(TsEncodingType.UNCOMPRESSED).chunkSize(256)
                .retention(1000);

        assertThat(redis.tsAdd(KEY, 1000L, 1.0, args)).isEqualTo(1000L);

        TsInfoValue<String> info = redis.tsInfo(KEY);
        assertThat(info.getLabels()).containsExactlyEntriesOf(labels);
        assertThat(info.getDuplicatePolicy()).isSameAs(TsDuplicatePolicyType.FIRST);
        assertThat(info.getChunkType()).isSameAs(TsEncodingType.UNCOMPRESSED);
        assertThat(info.getIgnoreMaxTimeDiff()).isEqualTo(11L);
        assertThat(info.getIgnoreMaxValDiff()).isEqualTo(12.0);
    }

    /**
     * Scenario B04 (INCRBY / DECRBY): a series created by INCRBY or DECRBY with every option has exactly the given labels.
     */
    @Test
    void incrByDecrByStoreLabelsExactly() {

        Map<String, String> labels = labels("sensor", "temp", "area", "north");
        TsIncrByArgs args = new TsIncrByArgs().labels(labels).ignore(11, 12).duplicatePolicy(TsDuplicatePolicyType.MIN)
                .encoding(TsEncodingType.UNCOMPRESSED).chunkSize(256).retention(1000).timestamp(1000);

        assertThat(redis.tsIncrBy("{ts}:incr", 1.0, args)).isEqualTo(1000L);
        assertThat(redis.tsDecrBy("{ts}:decr", 1.0, args)).isEqualTo(1000L);

        for (String key : Arrays.asList("{ts}:incr", "{ts}:decr")) {
            TsInfoValue<String> info = redis.tsInfo(key);
            assertThat(info.getLabels()).as(key).containsExactlyEntriesOf(labels);
            assertThat(info.getDuplicatePolicy()).as(key).isSameAs(TsDuplicatePolicyType.MIN);
            assertThat(info.getChunkType()).as(key).isSameAs(TsEncodingType.UNCOMPRESSED);
            assertThat(info.getChunkSize()).as(key).isEqualTo(256);
            assertThat(info.getRetentionTime()).as(key).isEqualTo(1000);
            assertThat(info.getIgnoreMaxTimeDiff()).as(key).isEqualTo(11L);
            assertThat(info.getIgnoreMaxValDiff()).as(key).isEqualTo(12.0);
        }
    }

    // --- TS.MADD -----------------------------------------------------------------------------------------------------

    /**
     * Scenario B15: MADD for {@code {ts}:a}, {@code {ts}:b}, {@code {ts}:a} returns the timestamps in input order and stores
     * every sample.
     */
    @Test
    void maddReturnsTimestampsInInputOrder() {

        redis.tsCreate("{ts}:a", new TsCreateArgs().label("t", testName));
        redis.tsCreate("{ts}:b", new TsCreateArgs().label("t", testName));

        List<Long> result = madd(TsMAddValue.of("{ts}:a", 2000L, 1.0), TsMAddValue.of("{ts}:b", 1500L, 2.0),
                TsMAddValue.of("{ts}:a", 1000L, 3.0));

        assertThat(result).containsExactly(2000L, 1500L, 1000L);
        assertThat(storedSamples("{ts}:a")).isEqualTo(samples(1000, 3.0, 2000, 1.0));
        assertThat(storedSamples("{ts}:b")).isEqualTo(samples(1500, 2.0));
    }

    /**
     * Scenario B16: MADD partial failure. Under policy BLOCK with an existing sample, the duplicate gives {@code null}, the
     * accepted sample is stored, and the next command on the connection is unaffected.
     */
    @Test
    void maddPartialFailure() {

        redis.tsCreate(KEY, new TsCreateArgs().label("t", testName));
        redis.tsAdd(KEY, 1000L, 5.0);

        List<Long> result = madd(TsMAddValue.of(KEY, 1000L, 6.0), TsMAddValue.of(KEY, 2000L, 7.0));

        assertThat(result).containsExactly(null, 2000L);
        assertThat(storedSamples(KEY)).isEqualTo(samples(1000, 5.0, 2000, 7.0));

        assertThat(redis.tsAdd(KEY, 3000L, 8.0)).isEqualTo(3000L);
        assertThat(redis.tsInfo(KEY).getTotalSamples()).isEqualTo(3);
    }

    /**
     * Scenario B16 / B17: every sample rejected gives a list of {@code null}s, not an error.
     */
    @Test
    void maddAllRejected() {

        assertThat(madd(TsMAddValue.of(MISSING, 1000L, 1.0), TsMAddValue.of("{ts}:missing2", 1000L, 2.0))).containsExactly(null,
                null);
        assertThat(redis.exists(MISSING, "{ts}:missing2")).isEqualTo(0);
    }

    /**
     * Scenario A13 (MADD), through the API of every flavor and topology: a {@code null} or empty list, or a {@code null}
     * element, throws {@link IllegalArgumentException} and sends nothing.
     */
    @Test
    void maddRejectsNullAndEmptyThroughTheApi() {

        assertThatThrownBy(() -> madd((List<TsMAddValue<String>>) null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> madd(Collections.emptyList())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> madd(Arrays.asList(TsMAddValue.of(KEY, 1000L, 1.0), null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> madd(Arrays.asList(TsMAddValue.of("{a}:k", 1000L, 1.0), null, TsMAddValue.now("{b}:k", 1.0))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(redis.exists(KEY)).isEqualTo(0);
    }

    /**
     * Scenario A13: a {@code null} key or arguments object on the write commands throws {@link IllegalArgumentException}.
     */
    @Test
    void writesRejectNullArgumentsThroughTheApi() {

        assertThatThrownBy(() -> redis.tsAddNow(null, 1.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsAdd(KEY, 1000L, 1.0, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsIncrBy(null, 1.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsDecrBy(KEY, 1.0, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsDel(KEY, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(redis.exists(KEY)).isEqualTo(0);
    }

    // --- TS.INCRBY / TS.DECRBY ---------------------------------------------------------------------------------------

    /**
     * Scenario B18: INCRBY and DECRBY auto-create the series with labels.
     */
    @Test
    void incrByDecrByAutoCreateWithLabels() {

        redis.tsIncrBy("{ts}:incr", 1, new TsIncrByArgs().labels(f1Labels()));
        redis.tsDecrBy("{ts}:decr", 1, new TsIncrByArgs().label("t", testName).label("kind", "decr"));

        assertThat(redis.tsInfo("{ts}:incr").getLabels()).containsExactlyEntriesOf(f1Labels());
        assertThat(redis.tsInfo("{ts}:decr").getLabels()).containsExactlyEntriesOf(labels("t", testName, "kind", "decr"));
    }

    // --- TS.DEL ------------------------------------------------------------------------------------------------------

    /**
     * Scenario B19: DEL on F2 with {@code Range.create(2000, 4000)} deletes 3 samples (bounds inclusive); then
     * {@code Range.unbounded()} deletes the remaining 5.
     */
    @Test
    void delInclusiveAndUnbounded() {

        statsSeries();

        assertThat(redis.tsDel(F2, Range.create(2000L, 4000L))).isEqualTo(3);
        assertThat(storedSamples(F2).keySet()).containsExactly(1000L, 5000L, 6000L, 7000L, 8000L);

        assertThat(redis.tsDel(F2, Range.unbounded())).isEqualTo(5);
        assertThat(storedSamples(F2)).isEmpty();
        assertThat(redis.tsInfo(F2).getTotalSamples()).isEqualTo(0);
    }

    /**
     * Scenario B19: a range ending before 0 (exclusive upper bound 0) throws {@link IllegalArgumentException} on the client for
     * RANGE, REVRANGE (also with {@code AGGREGATION ... EMPTY}) and DEL; nothing is sent, so the sample at timestamp 0 is still
     * there.
     */
    @Test
    void rangeEndingBeforeZeroIsRejected() {

        redis.tsAdd(F1, 0L, 5.0);
        redis.tsAdd(F1, 1000L, 1.0);
        Range<Long> beforeZero = Range.from(Boundary.unbounded(), Boundary.excluding(0L));

        assertThatThrownBy(() -> redis.tsRange(F1, beforeZero)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                () -> redis.tsRange(F1, beforeZero, new TsRangeArgs().aggregation(100, TsAggregationType.AVG).empty()))
                        .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsRevRange(F1, beforeZero)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsDel(F1, beforeZero)).isInstanceOf(IllegalArgumentException.class);
        assertThat(redis.tsRange(F1, Range.unbounded())).containsExactly(TsSample.of(0, 5.0), TsSample.of(1000, 1.0));
    }

    /**
     * Scenario B19: an exclusive lower bound {@code excluding(2000)..4000} deletes 2 samples (3000, 4000).
     */
    @Test
    void delExclusiveBound() {

        statsSeries();

        assertThat(redis.tsDel(F2, Range.from(Boundary.excluding(2000L), Boundary.including(4000L)))).isEqualTo(2);
        assertThat(storedSamples(F2).keySet()).containsExactly(1000L, 2000L, 5000L, 6000L, 7000L, 8000L);

        assertThat(redis.tsDel(F2, Range.from(Boundary.including(5000L), Boundary.excluding(7000L)))).isEqualTo(2);
        assertThat(storedSamples(F2).keySet()).containsExactly(1000L, 2000L, 7000L, 8000L);
    }

    // --- TS.INFO after writes ----------------------------------------------------------------------------------------

    /**
     * Scenario G02b: INFO DEBUG of F1 has one chunk with start timestamp 1000, end timestamp 3000, 3 samples, size &gt; 0 and
     * bytesPerSample &gt; 0.
     */
    @Test
    void infoDebugWithSamples() {

        simpleSeries();

        TsInfoValue<String> debug = redis.tsInfo(F1, true);
        assertThat(debug.getKeySelfName()).isEqualTo(F1);
        assertThat(debug.getChunks()).hasSize(1);

        TsInfoValue.Chunk chunk = debug.getChunks().get(0);
        assertThat(chunk.getStartTimestamp()).isEqualTo(1000);
        assertThat(chunk.getEndTimestamp()).isEqualTo(3000);
        assertThat(chunk.getSamples()).isEqualTo(3);
        assertThat(chunk.getSize()).isGreaterThan(0);
        assertThat(chunk.getBytesPerSample()).isGreaterThan(0);
    }

    // --- NaN and Infinity --------------------------------------------------------------------------------------------

    /**
     * Scenario H01 (writes): ADD and MADD accept NaN (Redis 8.6+); the stored value is NaN.
     */
    @Test
    void nanWrites() {

        assumeVersion("8.6");

        assertThat(redis.tsAdd(KEY, 1000L, Double.NaN)).isEqualTo(1000L);
        assertThat(madd(TsMAddValue.of(KEY, 2000L, Double.NaN), TsMAddValue.of(KEY, 3000L, 3.0))).containsExactly(2000L, 3000L);

        Map<Long, Double> stored = storedSamples(KEY);
        assertThat(stored.keySet()).containsExactly(1000L, 2000L, 3000L);
        assertThat(stored.get(1000L)).isNaN();
        assertThat(stored.get(2000L)).isNaN();
        assertThat(stored.get(3000L)).isEqualTo(3.0);
    }

    // --- TS.CREATERULE / TS.DELETERULE -------------------------------------------------------------------------------

    /**
     * Find the rule of {@code info} whose destination is {@code destKey}.
     */
    protected static TsInfoValue.Rule<String> ruleTo(TsInfoValue<String> info, String destKey) {
        for (TsInfoValue.Rule<String> rule : info.getRules()) {
            if (destKey.equals(rule.getDestinationKey())) {
                return rule;
            }
        }
        throw new AssertionError("No rule to " + destKey + " in " + info.getRules());
    }

    /**
     * Scenario G03: F4. The source INFO has exactly one rule (destination {@code {ts}:dst}, bucket 1000, aggregation AVG,
     * alignment 0) and no source key; the destination INFO has {@code sourceKey} = the source and no rules. The closed bucket
     * 1000 on the destination holds 15 (fixture F4), read back with a raw TS.RANGE.
     */
    @Test
    void createRuleInfo() {

        compactionPair();

        TsInfoValue<String> source = redis.tsInfo(SRC);
        assertThat(source.getRules()).hasSize(1);
        TsInfoValue.Rule<String> rule = source.getRules().get(0);
        assertThat(rule.getDestinationKey()).isEqualTo(DST);
        assertThat(rule.getBucketDuration()).isEqualTo(1000);
        assertThat(rule.getAggregation()).isSameAs(TsAggregationType.AVG);
        assertThat(rule.getAlignment()).isEqualTo(0);
        assertThat(source.getSourceKey()).isNull();

        TsInfoValue<String> destination = redis.tsInfo(DST);
        assertThat(destination.getSourceKey()).isEqualTo(SRC);
        assertThat(destination.getRules()).isEmpty();

        assertThat(storedSamples(DST)).isEqualTo(samples(1000, 15.0));
    }

    /**
     * Scenario G03: every aggregation that the 8.0 floor supports is accepted by CREATERULE and comes back in the source INFO
     * as the same {@link TsAggregationType} constant (TS.INFO sends the token in uppercase). One source can have several rules.
     */
    @Test
    void createRuleEveryAggregationRoundTrips() {

        redis.tsCreate(SRC, new TsCreateArgs().label("t", testName));
        List<TsAggregationType> aggregations = new ArrayList<>();
        for (TsAggregationType aggregation : TsAggregationType.values()) {
            if (aggregation != TsAggregationType.COUNTNAN && aggregation != TsAggregationType.COUNTALL) {
                aggregations.add(aggregation);
            }
        }
        for (TsAggregationType aggregation : aggregations) {
            String dest = "{ts}:dst:" + aggregation.name();
            redis.tsCreate(dest, new TsCreateArgs().label("t", testName));
            assertThat(redis.tsCreateRule(SRC, dest, aggregation, 1000)).isEqualTo("OK");
        }

        TsInfoValue<String> info = redis.tsInfo(SRC);
        assertThat(info.getRules()).hasSize(aggregations.size());
        for (TsAggregationType aggregation : aggregations) {
            TsInfoValue.Rule<String> rule = ruleTo(info, "{ts}:dst:" + aggregation.name());
            assertThat(rule.getAggregation()).as(aggregation.name()).isSameAs(aggregation);
            assertThat(rule.getBucketDuration()).isEqualTo(1000);
            assertThat(rule.getAlignment()).isEqualTo(0);
        }
    }

    /**
     * Scenario G03: the aggregations {@code countNaN} and {@code countAll} (Redis 8.6+, Javadoc of {@code tsCreateRule})
     * round-trip through CREATERULE and INFO.
     */
    @Test
    void createRuleCountNanAndCountAll() {

        assumeVersion("8.6");

        redis.tsCreate(SRC, new TsCreateArgs().label("t", testName));
        redis.tsCreate("{ts}:dst:nan", new TsCreateArgs().label("t", testName));
        redis.tsCreate("{ts}:dst:all", new TsCreateArgs().label("t", testName));
        assertThat(redis.tsCreateRule(SRC, "{ts}:dst:nan", TsAggregationType.COUNTNAN, 1000)).isEqualTo("OK");
        assertThat(redis.tsCreateRule(SRC, "{ts}:dst:all", TsAggregationType.COUNTALL, 1000)).isEqualTo("OK");

        TsInfoValue<String> info = redis.tsInfo(SRC);
        assertThat(ruleTo(info, "{ts}:dst:nan").getAggregation()).isSameAs(TsAggregationType.COUNTNAN);
        assertThat(ruleTo(info, "{ts}:dst:all").getAggregation()).isSameAs(TsAggregationType.COUNTALL);
    }

    /**
     * Scenario G04 (INFO): CREATERULE with alignTimestamp 500 → the source INFO reports alignment 500, with the given bucket
     * and aggregation.
     */
    @Test
    void createRuleWithAlignment() {

        redis.tsCreate(SRC, new TsCreateArgs().label("t", testName));
        redis.tsCreate(DST, new TsCreateArgs().label("t", testName));

        assertThat(redis.tsCreateRule(SRC, DST, TsAggregationType.MIN, 1000, 500)).isEqualTo("OK");

        TsInfoValue<String> info = redis.tsInfo(SRC);
        assertThat(info.getRules()).hasSize(1);
        TsInfoValue.Rule<String> rule = info.getRules().get(0);
        assertThat(rule.getDestinationKey()).isEqualTo(DST);
        assertThat(rule.getBucketDuration()).isEqualTo(1000);
        assertThat(rule.getAggregation()).isSameAs(TsAggregationType.MIN);
        assertThat(rule.getAlignment()).isEqualTo(500);
        assertThat(redis.tsInfo(DST).getSourceKey()).isEqualTo(SRC);
    }

    /**
     * Scenario A18, through the API of every flavor and topology: a {@code null} key or aggregation throws
     * {@link IllegalArgumentException} (Javadoc of {@code tsCreateRule} / {@code tsDeleteRule}).
     */
    @Test
    void createRuleAndDeleteRuleRejectNullArgumentsThroughTheApi() {

        assertThatThrownBy(() -> redis.tsCreateRule(null, DST, TsAggregationType.AVG, 1000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsCreateRule(SRC, null, TsAggregationType.AVG, 1000, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsCreateRule(SRC, DST, null, 1000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsDeleteRule(SRC, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsDeleteRule(null, DST)).isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * Scenario A18b, through the API of every flavor and topology: a negative alignTimestamp throws
     * {@link IllegalArgumentException} on the client, not the server's {@code TSDB: Couldn't parse alignTimestamp}, so no
     * command is sent and no rule is created; alignment 0 is accepted.
     */
    @Test
    void createRuleRejectsNegativeAlignmentThroughTheApi() {

        redis.tsCreate(SRC, new TsCreateArgs().label("t", testName));
        redis.tsCreate(DST, new TsCreateArgs().label("t", testName));

        assertThatThrownBy(() -> redis.tsCreateRule(SRC, DST, TsAggregationType.AVG, 1000, -1))
                .isInstanceOf(IllegalArgumentException.class).isNotInstanceOf(RedisCommandExecutionException.class);
        assertThat(redis.tsInfo(SRC).getRules()).isEmpty();
        assertThat(redis.tsInfo(DST).getSourceKey()).isNull();

        assertThat(redis.tsCreateRule(SRC, DST, TsAggregationType.AVG, 1000, 0)).isEqualTo("OK");
        assertThat(ruleTo(redis.tsInfo(SRC), DST).getAlignment()).isEqualTo(0);
    }

    // --- single-key reads: helpers -----------------------------------------------------------------------------------

    protected static final String NAN = "{ts}:nan";

    /**
     * The WRONGTYPE message of a TS read on a string key (observed on 8.10.0: TS.GET, TS.RANGE and TS.REVRANGE reply
     * {@code ERR WRONGTYPE …}, TS.READ replies {@code WRONGTYPE …}).
     */
    protected static final String WRONGTYPE = "WRONGTYPE Operation against a key holding the wrong kind of value";

    protected static TsSample sample(long timestamp, double... values) {

        List<Double> list = new ArrayList<>();
        for (double value : values) {
            list.add(value);
        }
        return TsSample.of(timestamp, list);
    }

    protected static List<TsSample> rows(TsSample... samples) {
        return Arrays.asList(samples);
    }

    protected static List<Long> timestamps(List<TsSample> samples) {

        List<Long> result = new ArrayList<>();
        for (TsSample sample : samples) {
            result.add(sample.getTimestamp());
        }
        return result;
    }

    protected static List<Double> firstValues(List<TsSample> samples) {

        List<Double> result = new ArrayList<>();
        for (TsSample sample : samples) {
            result.add(sample.getValue());
        }
        return result;
    }

    /**
     * Fixture F7 {@code nanSeries} (Redis 8.6+): {@code {ts}:nan} with the values 1, NaN, 3, NaN at 1000, 2000, 3000, 4000.
     */
    protected void nanSeries() {
        redis.tsCreate(NAN, new TsCreateArgs().label("t", testName));
        redis.tsAdd(NAN, 1000L, 1.0);
        redis.tsAdd(NAN, 2000L, Double.NaN);
        redis.tsAdd(NAN, 3000L, 3.0);
        redis.tsAdd(NAN, 4000L, Double.NaN);
    }

    protected static TsRangeArgs agg(long bucket, TsAggregation... aggregations) {
        return new TsRangeArgs().aggregation(bucket, aggregations);
    }

    /**
     * Read the TS.MADD element of a {@link TransactionResult}. The reactive subclass overrides this, because the reactive
     * {@code tsMAdd} produces {@code Value<Long>} elements.
     */
    @SuppressWarnings("unchecked")
    protected List<Long> maddResultInTransaction(Object element) {
        return (List<Long>) element;
    }

    /**
     * A dedicated connection with its async API, for the pipelining test (L01). The subclasses open it with their protocol and
     * topology.
     */
    protected static final class Pipeline implements AutoCloseable {

        final StatefulConnection<String, String> connection;

        final RedisTimeSeriesAsyncCommands<String> async;

        private final Runnable shutdown;

        protected Pipeline(StatefulConnection<String, String> connection, RedisTimeSeriesAsyncCommands<String> async,
                Runnable shutdown) {
            this.connection = connection;
            this.async = async;
            this.shutdown = shutdown;
        }

        @Override
        public void close() {
            connection.close();
            shutdown.run();
        }

    }

    protected Pipeline openPipeline() {

        RedisClient client = RedisClient.create(TestClientResources.get(),
                RedisURI.create(TestSettings.host(), TestSettings.port()));
        StatefulRedisConnection<String, String> connection = client.connect();
        return new Pipeline(connection, connection.async(), client::shutdown);
    }

    // --- TS.GET ------------------------------------------------------------------------------------------------------

    /**
     * Scenario C01: GET on a series without samples returns {@code null}, with and without LATEST.
     */
    @Test
    void getEmptySeries() {

        redis.tsCreate(KEY, new TsCreateArgs().label("t", testName));

        assertThat(redis.tsGet(KEY)).isNull();
        assertThat(redis.tsGet(KEY, true)).isNull();
        assertThat(redis.tsGet(KEY, false)).isNull();
    }

    /**
     * Scenario C01: GET on F1 returns the latest sample (3000, 3.0); LATEST has no effect on a series that is not a compaction.
     */
    @Test
    void getLatestSample() {

        simpleSeries();

        TsSample sample = redis.tsGet(F1);
        assertThat(sample).isEqualTo(TsSample.of(3000, 3.0));
        assertThat(sample.getTimestamp()).isEqualTo(3000);
        assertThat(sample.getValue()).isEqualTo(3.0);
        assertThat(sample.getValues()).containsExactly(3.0);
        assertThat(redis.tsGet(F1, true)).isEqualTo(TsSample.of(3000, 3.0));
        assertThat(redis.tsGet(F1, false)).isEqualTo(TsSample.of(3000, 3.0));
    }

    // --- TS.RANGE / TS.REVRANGE --------------------------------------------------------------------------------------

    /**
     * Scenario C03: F1. {@code Range.create(1000, 2000)} → 2 samples; unbounded → 3; REVRANGE returns the same samples in
     * descending order.
     */
    @Test
    void rangeInclusiveAndUnbounded() {

        simpleSeries();

        assertThat(redis.tsRange(F1, Range.create(1000L, 2000L))).containsExactly(TsSample.of(1000, 1.0),
                TsSample.of(2000, 2.0));
        assertThat(redis.tsRange(F1, Range.unbounded())).containsExactly(TsSample.of(1000, 1.0), TsSample.of(2000, 2.0),
                TsSample.of(3000, 3.0));
        assertThat(redis.tsRevRange(F1, Range.create(1000L, 2000L))).containsExactly(TsSample.of(2000, 2.0),
                TsSample.of(1000, 1.0));
        assertThat(redis.tsRevRange(F1, Range.unbounded())).containsExactly(TsSample.of(3000, 3.0), TsSample.of(2000, 2.0),
                TsSample.of(1000, 1.0));
    }

    /**
     * Scenario C03: F1. An exclusive lower bound {@code excluding(1000)..unbounded} → (2000), (3000); one inclusive side with
     * the other unbounded.
     */
    @Test
    void rangeExclusiveLowerAndHalfUnbounded() {

        simpleSeries();

        assertThat(redis.tsRange(F1, Range.from(Boundary.excluding(1000L), Boundary.unbounded())))
                .containsExactly(TsSample.of(2000, 2.0), TsSample.of(3000, 3.0));
        assertThat(redis.tsRange(F1, Range.from(Boundary.unbounded(), Boundary.including(2000L))))
                .containsExactly(TsSample.of(1000, 1.0), TsSample.of(2000, 2.0));
        assertThat(redis.tsRevRange(F1, Range.from(Boundary.excluding(1000L), Boundary.unbounded())))
                .containsExactly(TsSample.of(3000, 3.0), TsSample.of(2000, 2.0));
    }

    /**
     * Scenario C03: from &gt; to, and a range without samples, return an empty list.
     */
    @Test
    void rangeEmptyResults() {

        simpleSeries();

        assertThat(redis.tsRange(F1, Range.create(3000L, 1000L))).isEmpty();
        assertThat(redis.tsRevRange(F1, Range.create(3000L, 1000L))).isEmpty();
        assertThat(redis.tsRange(F1, Range.create(4000L, 5000L))).isEmpty();
        assertThat(redis.tsRange(F1, Range.from(Boundary.excluding(1000L), Boundary.excluding(2000L)))).isEmpty();
    }

    /**
     * Scenario C03: RANGE on a series without samples returns an empty list.
     */
    @Test
    void rangeOnEmptySeries() {

        redis.tsCreate(KEY, new TsCreateArgs().label("t", testName));

        assertThat(redis.tsRange(KEY, Range.unbounded())).isEmpty();
        assertThat(redis.tsRevRange(KEY, Range.unbounded())).isEmpty();
        assertThat(redis.tsRange(KEY, Range.unbounded(), agg(1000, TsAggregationType.AVG))).isEmpty();
    }

    /**
     * Scenario C13: F2. RANGE {@code excluding(2000)..excluding(5000)} → ts 3000, 4000; REVRANGE → 4000, 3000.
     */
    @Test
    void rangeExclusiveBothBounds() {

        statsSeries();

        Range<Long> range = Range.from(Boundary.excluding(2000L), Boundary.excluding(5000L));
        assertThat(redis.tsRange(F2, range)).containsExactly(TsSample.of(3000, 4.0), TsSample.of(4000, 4.0));
        assertThat(redis.tsRevRange(F2, range)).containsExactly(TsSample.of(4000, 4.0), TsSample.of(3000, 4.0));
    }

    /**
     * Scenario C07 (Redis 8.8+): F2, bucket 3000, {@code min,avg,max} → rows (0, [2, 3, 4]), (3000, [4, 4.333333333333333, 5]),
     * (6000, [5, 7, 9]); {@code getValue()} is the first value; REVRANGE returns the rows reversed; an empty window returns an
     * empty list.
     */
    @Test
    void rangeSeveralAggregations() {

        assumeVersion("8.8");
        statsSeries();

        TsRangeArgs args = agg(3000, TsAggregationType.MIN, TsAggregationType.AVG, TsAggregationType.MAX);
        List<TsSample> range = redis.tsRange(F2, Range.unbounded(), args);

        assertThat(range).containsExactly(sample(0, 2, 3, 4), sample(3000, 4, 4.333333333333333, 5), sample(6000, 5, 7, 9));
        assertThat(firstValues(range)).containsExactly(2.0, 4.0, 5.0);
        assertThat(range.get(1).getValues()).containsExactly(4.0, 4.333333333333333, 5.0);

        assertThat(redis.tsRevRange(F2, Range.unbounded(),
                agg(3000, TsAggregationType.MIN, TsAggregationType.AVG, TsAggregationType.MAX)))
                        .containsExactly(sample(6000, 5, 7, 9), sample(3000, 4, 4.333333333333333, 5), sample(0, 2, 3, 4));
        assertThat(redis.tsRange(F2, Range.create(10000L, 20000L),
                agg(3000, TsAggregationType.MIN, TsAggregationType.AVG, TsAggregationType.MAX))).isEmpty();
    }

    /**
     * Scenario A15, through the API of every flavor and topology: ALIGN, BUCKETTIMESTAMP or EMPTY without AGGREGATION throws
     * {@link IllegalArgumentException}, not a server error, so nothing is sent.
     */
    @Test
    void rangeRejectsAggregationOnlyOptionsThroughTheApi() {

        simpleSeries();

        assertThatThrownBy(() -> redis.tsRange(F1, Range.unbounded(), new TsRangeArgs().empty()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsRange(F1, Range.unbounded(), new TsRangeArgs().align(0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                () -> redis.tsRevRange(F1, Range.unbounded(), new TsRangeArgs().bucketTimestamp(TsBucketTimestamp.END)))
                        .isInstanceOf(IllegalArgumentException.class);
        assertThat(redis.tsRange(F1, Range.unbounded())).hasSize(3);
    }

    /**
     * Scenario A08 / A19, through the API of every flavor and topology: {@code null} arguments and an exclusive bound at the
     * {@code Long} edge throw {@link IllegalArgumentException}.
     */
    @Test
    void readsRejectNullArgumentsThroughTheApi() {

        assertThatThrownBy(() -> redis.tsGet(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsGet(null, true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsRange(KEY, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsRange(KEY, Range.unbounded(), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsRevRange(null, Range.unbounded())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsRange(KEY, Range.from(Boundary.excluding(Long.MAX_VALUE), Boundary.unbounded())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsRead(KEY, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsRead(KEY, TsReadOffset.earliest(), null)).isInstanceOf(IllegalArgumentException.class);
    }

    // --- NaN (Redis 8.6+) --------------------------------------------------------------------------------------------

    /**
     * Scenario H01 (reads, Redis 8.6+): F7. GET, RANGE and REVRANGE return the stored NaN values.
     */
    @Test
    void nanReads() {

        assumeVersion("8.6");
        nanSeries();

        TsSample latest = redis.tsGet(NAN);
        assertThat(latest.getTimestamp()).isEqualTo(4000);
        assertThat(latest.getValue()).isNaN();
        assertThat(redis.tsRange(NAN, Range.unbounded())).containsExactly(TsSample.of(1000, 1.0), TsSample.of(2000, Double.NaN),
                TsSample.of(3000, 3.0), TsSample.of(4000, Double.NaN));
        assertThat(redis.tsRevRange(NAN, Range.unbounded())).containsExactly(TsSample.of(4000, Double.NaN),
                TsSample.of(3000, 3.0), TsSample.of(2000, Double.NaN), TsSample.of(1000, 1.0));
    }

    // --- TS.READ (non-blocking) --------------------------------------------------------------------------------------

    /**
     * Scenario F01 (Redis 8.10+): F1. {@code from(0)} → all 3; {@code from(2000)} (inclusive) → 2; {@code earliest()} → all;
     * {@code latest()} → (3000); {@code newSamples()} without BLOCK → empty.
     */
    @Test
    @EnabledOnCommand("TS.READ")
    void readOffsets() {

        simpleSeries();
        List<TsSample> all = rows(TsSample.of(1000, 1.0), TsSample.of(2000, 2.0), TsSample.of(3000, 3.0));

        assertThat(redis.tsRead(F1, TsReadOffset.from(0))).isEqualTo(all);
        assertThat(redis.tsRead(F1, TsReadOffset.from(2000))).containsExactly(TsSample.of(2000, 2.0), TsSample.of(3000, 3.0));
        assertThat(redis.tsRead(F1, TsReadOffset.earliest())).isEqualTo(all);
        assertThat(redis.tsRead(F1, TsReadOffset.newest())).containsExactly(TsSample.of(3000, 3.0));
        assertThat(redis.tsRead(F1, TsReadOffset.newSamples())).isEmpty();
        assertThat(redis.tsRead(F1, TsReadOffset.from(0), new TsReadArgs())).isEqualTo(all);
    }

    /**
     * Scenario A11 / A17 (READ), through the API of every flavor and topology: invalid TS.READ arguments throw
     * {@link IllegalArgumentException} before anything is sent.
     */
    @Test
    void readRejectsInvalidArgumentsThroughTheApi() {

        assertThatThrownBy(() -> TsReadOffset.from(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TsReadArgs().block(100, 5).maxCount(3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsRead(null, TsReadOffset.earliest())).isInstanceOf(IllegalArgumentException.class);
    }

    // --- execution modes ---------------------------------------------------------------------------------------------

    /**
     * Scenario L01: async pipeline with auto-flush off. A TS.MADD with a rejected sample, then TS.GET, TS.RANGE and TS.ADD are
     * queued and flushed together; each future gets its own reply.
     */
    @Test
    void asyncPipelineAlignment() throws Exception {

        redis.tsCreate(KEY, new TsCreateArgs().label("t", testName));
        redis.tsAdd(KEY, 1000L, 5.0);

        try (Pipeline pipeline = openPipeline()) {

            pipeline.connection.setAutoFlushCommands(false);
            RedisTimeSeriesAsyncCommands<String> async = pipeline.async;

            RedisFuture<List<Long>> madd = async
                    .tsMAdd(Arrays.asList(TsMAddValue.of(KEY, 1000L, 9.0), TsMAddValue.of(KEY, 2000L, 2.0)));
            RedisFuture<TsSample> get = async.tsGet(KEY);
            RedisFuture<List<TsSample>> range = async.tsRange(KEY, Range.unbounded());
            RedisFuture<Long> add = async.tsAdd(KEY, 3000L, 3.0);
            RedisFuture<List<TsSample>> rangeAfter = async.tsRevRange(KEY, Range.unbounded(), new TsRangeArgs().count(1));

            assertThat(madd.isDone()).isFalse();
            pipeline.connection.flushCommands();

            assertThat(madd.get(10, TimeUnit.SECONDS)).containsExactly(null, 2000L);
            assertThat(get.get(10, TimeUnit.SECONDS)).isEqualTo(TsSample.of(2000, 2.0));
            assertThat(range.get(10, TimeUnit.SECONDS)).containsExactly(TsSample.of(1000, 5.0), TsSample.of(2000, 2.0));
            assertThat(add.get(10, TimeUnit.SECONDS)).isEqualTo(3000L);
            assertThat(rangeAfter.get(10, TimeUnit.SECONDS)).containsExactly(TsSample.of(3000, 3.0));
        }
    }

    /**
     * Scenario L02: MULTI/EXEC on standalone. CREATE, ADD, MADD, RANGE and GET in one transaction → the
     * {@link TransactionResult} has one entry per command, in order, with the type of each command's result.
     */
    @Test
    void transactionWithReads() {

        redis.multi();
        redis.tsCreate(KEY, new TsCreateArgs().label("t", testName));
        redis.tsAdd(KEY, 1000L, 1.0);
        redis.tsMAdd(Arrays.asList(TsMAddValue.of(KEY, 2000L, 2.0), TsMAddValue.of(KEY, 3000L, 3.0)));
        redis.tsRange(KEY, Range.unbounded());
        redis.tsGet(KEY);
        TransactionResult result = redis.exec();

        assertThat(result.wasDiscarded()).isFalse();
        assertThat(result).hasSize(5);
        assertThat((String) result.get(0)).isEqualTo("OK");
        assertThat((Long) result.get(1)).isEqualTo(1000L);
        assertThat(maddResultInTransaction(result.get(2))).containsExactly(2000L, 3000L);
        assertThat(result.<List<TsSample>> get(3)).containsExactly(TsSample.of(1000, 1.0), TsSample.of(2000, 2.0),
                TsSample.of(3000, 3.0));
        assertThat((TsSample) result.get(4)).isEqualTo(TsSample.of(3000, 3.0));
    }

    /**
     * Scenario L02 (MADD partial failure): inside MULTI/EXEC, a TS.MADD with a sample rejected under policy BLOCK gives
     * {@code [null, ts]} at its position, as outside a transaction (a {@code null} element means the server rejected that
     * sample); the commands after it get their own replies.
     */
    @Test
    void transactionWithMAddPartialFailure() {

        redis.multi();
        redis.tsCreate(KEY, new TsCreateArgs().label("t", testName));
        redis.tsAdd(KEY, 1000L, 1.0);
        redis.tsMAdd(Arrays.asList(TsMAddValue.of(KEY, 1000L, 2.0), TsMAddValue.of(KEY, 2000L, 3.0)));
        redis.tsRange(KEY, Range.unbounded());
        redis.tsGet(KEY);
        TransactionResult result = redis.exec();

        assertThat(result.wasDiscarded()).isFalse();
        assertThat(result).hasSize(5);
        assertThat((String) result.get(0)).isEqualTo("OK");
        assertThat((Long) result.get(1)).isEqualTo(1000L);
        assertThat(result.<List<TsSample>> get(3)).containsExactly(TsSample.of(1000, 1.0), TsSample.of(2000, 3.0));
        assertThat((TsSample) result.get(4)).isEqualTo(TsSample.of(2000, 3.0));
        assertThat((Object) result.get(2)).isNotInstanceOf(Throwable.class);
        assertThat(maddResultInTransaction(result.get(2))).containsExactly(null, 2000L);
    }

    // --- label-index reads: helpers ----------------------------------------------------------------------------------

    protected static final String F1B = "{ts}:f1b";

    protected static final String G1 = "{ts}:g1";

    protected static final String G2 = "{ts}:g2";

    /**
     * The isolation filter {@code t=<testMethodName>}.
     */
    protected TsFilter isolation() {
        return TsFilter.equal("t", testName);
    }

    /**
     * Series {@code {ts}:f1b} with labels {@code t=<test>, sensor=hum, area=south} (scenario D03) and samples (1000, 10),
     * (2000, 20).
     */
    protected void secondSeries() {
        redis.tsCreate(F1B, new TsCreateArgs().labels(labels("t", testName, "sensor", "hum", "area", "south")));
        redis.tsAdd(F1B, 1000L, 10.0);
        redis.tsAdd(F1B, 2000L, 20.0);
    }

    /**
     * Fixture F3 {@code groupPair}: {@code {ts}:g1} with labels {@code t=<test>, grp=x, src=a} and values 1, 2, 3;
     * {@code {ts}:g2} with labels {@code t=<test>, grp=x, src=b} and values 3, 4, 5; both at 1000, 2000, 3000.
     */
    protected void groupPair() {
        groupPair(G1, G2);
    }

    protected void groupPair(String g1, String g2) {
        redis.tsCreate(g1, new TsCreateArgs().labels(labels("t", testName, "grp", "x", "src", "a")));
        redis.tsCreate(g2, new TsCreateArgs().labels(labels("t", testName, "grp", "x", "src", "b")));
        for (int i = 0; i < 3; i++) {
            redis.tsAdd(g1, (i + 1) * 1000L, 1.0 + i);
            redis.tsAdd(g2, (i + 1) * 1000L, 3.0 + i);
        }
    }

    /**
     * Results keyed by series key. {@link #get(Object)} of a missing key fails with that key and the keys found, instead of
     * returning {@code null} and failing later with a {@link NullPointerException}.
     */
    protected static class ResultsByKey<T> extends LinkedHashMap<String, T> {

        @Override
        public T get(Object key) {

            if (!containsKey(key)) {
                throw new AssertionError("No result for key " + key + "; keys found: " + keySet());
            }

            return super.get(key);
        }

    }

    protected static Map<String, TsMGetValue<String>> mgetByKey(List<TsMGetValue<String>> values) {

        Map<String, TsMGetValue<String>> result = new ResultsByKey<>();
        for (TsMGetValue<String> value : values) {
            assertThat(result.put(value.getKey(), value)).as("duplicate key " + value.getKey()).isNull();
        }
        return result;
    }

    protected static Map<String, TsSeries<String>> seriesByKey(List<TsSeries<String>> series) {

        Map<String, TsSeries<String>> result = new ResultsByKey<>();
        for (TsSeries<String> entry : series) {
            assertThat(entry.isGrouped()).isFalse();
            assertThat(result.put(entry.getKey(), entry)).as("duplicate key " + entry.getKey()).isNull();
        }
        return result;
    }

    protected static List<String> keys(List<TsMGetValue<String>> values) {

        List<String> result = new ArrayList<>();
        for (TsMGetValue<String> value : values) {
            result.add(value.getKey());
        }
        return result;
    }

    protected static List<String> seriesKeys(List<TsSeries<String>> series) {

        List<String> result = new ArrayList<>();
        for (TsSeries<String> entry : series) {
            result.add(entry.getKey());
        }
        return result;
    }

    /**
     * The one group of a GROUPBY reply.
     */
    protected static TsSeries<String> onlyGroup(List<TsSeries<String>> series) {

        assertThat(series).hasSize(1);
        assertThat(series.get(0).isGrouped()).isTrue();
        return series.get(0);
    }

    // --- TS.MGET -----------------------------------------------------------------------------------------------------

    /**
     * Scenario D01: F1 + {@code {ts}:f1b}. Without an option the labels are empty; WITHLABELS returns all labels in server
     * order; SELECTED_LABELS {@code area, missing} returns {@code area=north} and {@code missing=null}. Order-insensitive.
     */
    @Test
    void mgetLabelModes() {

        simpleSeries();
        secondSeries();

        Map<String, TsMGetValue<String>> plain = mgetByKey(redis.tsMGet(isolation()));
        assertThat(plain).containsOnlyKeys(F1, F1B);
        assertThat(plain.get(F1).getLabels()).isEmpty();
        assertThat(plain.get(F1).getSample()).isEqualTo(TsSample.of(3000, 3.0));
        assertThat(plain.get(F1B).getLabels()).isEmpty();
        assertThat(plain.get(F1B).getSample()).isEqualTo(TsSample.of(2000, 20.0));

        Map<String, TsMGetValue<String>> withLabels = mgetByKey(redis.tsMGet(new TsMGetArgs().withLabels(), isolation()));
        assertThat(withLabels.get(F1).getLabels()).containsExactly(entry("t", testName), entry("sensor", "temp"),
                entry("area", "north"));
        assertThat(withLabels.get(F1B).getLabels()).containsExactly(entry("t", testName), entry("sensor", "hum"),
                entry("area", "south"));
        assertThat(withLabels.get(F1).getSample()).isEqualTo(TsSample.of(3000, 3.0));

        Map<String, TsMGetValue<String>> selected = mgetByKey(
                redis.tsMGet(new TsMGetArgs().selectedLabels("area", "missing"), isolation()));
        assertThat(selected.get(F1).getLabels()).containsExactly(entry("area", "north"), entry("missing", null));
        assertThat(selected.get(F1B).getLabels()).containsExactly(entry("area", "south"), entry("missing", null));
    }

    /**
     * Scenario D01: a series without samples has a {@code null} sample; no match → empty list.
     */
    @Test
    void mgetEmptySeriesAndNoMatch() {

        redis.tsCreate(KEY, new TsCreateArgs().label("t", testName));

        List<TsMGetValue<String>> values = redis.tsMGet(isolation());
        assertThat(values).hasSize(1);
        assertThat(values.get(0).getKey()).isEqualTo(KEY);
        assertThat(values.get(0).getSample()).isNull();
        assertThat(values.get(0).getLabels()).isEmpty();

        assertThat(redis.tsMGet(TsFilter.equal("t", testName + "-none"))).isEmpty();
    }

    /**
     * Scenario D03: a label value with a space matches through {@code raw("room=living room")}, because each filter is one RESP
     * argument; a quoted value is taken literally and matches nothing. {@code equal} rejects the space on the client.
     */
    @Test
    void rawFilterWithSpaceInValue() {

        redis.tsCreate(F1, new TsCreateArgs().label("t", testName).label("room", "living room"));

        assertThat(redis.tsQueryIndex(isolation(), TsFilter.raw("room=living room"))).containsExactly(F1);
        assertThat(keys(redis.tsMGet(isolation(), TsFilter.raw("room=living room")))).containsExactly(F1);
        assertThat(redis.tsQueryIndex(isolation(), TsFilter.raw("room=\"living room\""))).isEmpty();
        assertThatThrownBy(() -> TsFilter.equal("room", "living room")).isInstanceOf(IllegalArgumentException.class);
    }

    // --- TS.MRANGE / TS.MREVRANGE ------------------------------------------------------------------------------------

    /**
     * Scenario D04: F1 and F2, raw MRANGE and MREVRANGE over the whole range and over {@code 2000..4000}: exact samples per
     * series, ascending for MRANGE and descending for MREVRANGE; no labels without a label option.
     */
    @Test
    void mrangeRaw() {

        simpleSeries();
        statsSeries();

        Map<String, TsSeries<String>> all = seriesByKey(redis.tsMRange(Range.unbounded(), isolation()));
        assertThat(all).containsOnlyKeys(F1, F2);
        assertThat(all.get(F1).getSamples()).containsExactly(TsSample.of(1000, 1.0), TsSample.of(2000, 2.0),
                TsSample.of(3000, 3.0));
        assertThat(firstValues(all.get(F2).getSamples())).containsExactly(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0);
        assertThat(timestamps(all.get(F2).getSamples())).containsExactly(1000L, 2000L, 3000L, 4000L, 5000L, 6000L, 7000L,
                8000L);
        assertThat(all.get(F1).getLabels()).isEmpty();
        assertThat(all.get(F1).getAggregations()).isEmpty();
        assertThat(all.get(F1).getReducer()).isNull();
        assertThat(all.get(F1).getGroup()).isNull();
        assertThat(all.get(F1).getSources()).isNull();

        Map<String, TsSeries<String>> window = seriesByKey(redis.tsMRange(Range.create(2000L, 4000L), isolation()));
        assertThat(timestamps(window.get(F1).getSamples())).containsExactly(2000L, 3000L);
        assertThat(timestamps(window.get(F2).getSamples())).containsExactly(2000L, 3000L, 4000L);

        Map<String, TsSeries<String>> reverse = seriesByKey(redis.tsMRevRange(Range.unbounded(), isolation()));
        assertThat(reverse.get(F1).getSamples()).containsExactly(TsSample.of(3000, 3.0), TsSample.of(2000, 2.0),
                TsSample.of(1000, 1.0));
        assertThat(firstValues(reverse.get(F2).getSamples())).containsExactly(9.0, 7.0, 5.0, 5.0, 4.0, 4.0, 4.0, 2.0);

        Map<String, TsSeries<String>> reverseWindow = seriesByKey(
                redis.tsMRevRange(Range.from(Boundary.excluding(2000L), Boundary.including(4000L)), isolation()));
        assertThat(timestamps(reverseWindow.get(F1).getSamples())).containsExactly(3000L);
        assertThat(timestamps(reverseWindow.get(F2).getSamples())).containsExactly(4000L, 3000L);
    }

    /**
     * Scenario D04: label modes on MRANGE and MREVRANGE: WITHLABELS gives all labels; SELECTED_LABELS {@code sensor} gives
     * {@code sensor=temp} on F1 and {@code sensor=null} on F2.
     */
    @Test
    void mrangeLabelModes() {

        simpleSeries();
        statsSeries();

        Map<String, TsSeries<String>> withLabels = seriesByKey(
                redis.tsMRange(Range.unbounded(), new TsMRangeArgs().withLabels(), isolation()));
        assertThat(withLabels.get(F1).getLabels()).containsExactly(entry("t", testName), entry("sensor", "temp"),
                entry("area", "north"));
        assertThat(withLabels.get(F2).getLabels()).containsExactly(entry("t", testName));
        assertThat(withLabels.get(F1).getSamples()).hasSize(3);

        Map<String, TsSeries<String>> selected = seriesByKey(
                redis.tsMRevRange(Range.unbounded(), new TsMRangeArgs().selectedLabels("sensor"), isolation()));
        assertThat(selected.get(F1).getLabels()).containsExactly(entry("sensor", "temp"));
        assertThat(selected.get(F2).getLabels()).containsExactly(entry("sensor", null));
        assertThat(selected.get(F2).getSamples().get(0)).isEqualTo(TsSample.of(8000, 9.0));
    }

    /**
     * Scenario D04: without GROUPBY, WITHLABELS returns a series' own labels named {@code __reducer__} and {@code __source__}.
     */
    @Test
    void mrangeKeepsReducerAndSourceLabelsWithoutGroupBy() {

        Map<String, String> labels = new LinkedHashMap<>();
        labels.put("t", testName);
        labels.put("__reducer__", "mine");
        labels.put("__source__", "sensor");
        redis.tsCreate(F1, new TsCreateArgs().labels(labels));
        redis.tsAdd(F1, 1000L, 1.0);

        Map<String, TsSeries<String>> series = seriesByKey(
                redis.tsMRange(Range.unbounded(), new TsMRangeArgs().withLabels(), isolation()));
        assertThat(series).containsKey(F1);
        assertThat(series.get(F1).getLabels()).containsExactly(entry("t", testName), entry("__reducer__", "mine"),
                entry("__source__", "sensor"));
    }

    /**
     * Scenario D04 / D05 (Redis 8.8+): several aggregations, bucket 3000 {@code min,avg,max}: F2 rows (0, [2, 3, 4]), (3000,
     * [4, 13/3, 5]), (6000, [5, 7, 9]); F1 rows (0, [1, 1.5, 2]), (3000, [3, 3, 3]); {@code getAggregations()} = the request's
     * list; with WITHLABELS the labels hold only the real labels; MREVRANGE reversed.
     */
    @Test
    void mrangeSeveralAggregations() {

        assumeVersion("8.8");
        simpleSeries();
        statsSeries();

        TsAggregation[] minAvgMax = { TsAggregationType.MIN, TsAggregationType.AVG, TsAggregationType.MAX };

        Map<String, TsSeries<String>> forward = seriesByKey(
                redis.tsMRange(Range.unbounded(), new TsMRangeArgs().aggregation(3000, minAvgMax).withLabels(), isolation()));
        assertThat(forward.get(F2).getSamples()).containsExactly(sample(0, 2, 3, 4), sample(3000, 4, 13.0 / 3, 5),
                sample(6000, 5, 7, 9));
        assertThat(forward.get(F1).getSamples()).containsExactly(sample(0, 1, 1.5, 2), sample(3000, 3, 3, 3));
        assertThat(forward.get(F2).getAggregations()).containsExactly(minAvgMax);
        assertThat(forward.get(F1).getAggregations()).containsExactly(minAvgMax);
        assertThat(forward.get(F2).getLabels()).containsExactly(entry("t", testName));
        assertThat(forward.get(F1).getLabels()).containsExactly(entry("t", testName), entry("sensor", "temp"),
                entry("area", "north"));
        assertThat(forward.get(F2).getSamples().get(1).getValue()).isEqualTo(4.0);

        Map<String, TsSeries<String>> reverse = seriesByKey(
                redis.tsMRevRange(Range.unbounded(), new TsMRangeArgs().aggregation(3000, minAvgMax), isolation()));
        assertThat(reverse.get(F2).getSamples()).containsExactly(sample(6000, 5, 7, 9), sample(3000, 4, 13.0 / 3, 5),
                sample(0, 2, 3, 4));
        assertThat(reverse.get(F2).getLabels()).isEmpty();
    }

    /**
     * Scenario D05 (Redis 8.8+): {@code getAggregations()} returns the request's aggregations in request order, also in an
     * order different from the server's metadata, and the labels never contain the {@code aggregators} metadata.
     */
    @Test
    void mrangeAggregationsFromTheRequest() {

        assumeVersion("8.8");
        statsSeries();

        List<TsSeries<String>> series = redis.tsMRange(Range.unbounded(),
                new TsMRangeArgs().aggregation(10000, TsAggregationType.COUNT, TsAggregationType.SUM).withLabels(),
                isolation());

        assertThat(series).hasSize(1);
        assertThat(series.get(0).getAggregations()).containsExactly(TsAggregationType.COUNT, TsAggregationType.SUM);
        assertThat(series.get(0).getLabels()).containsOnlyKeys("t");
        assertThat(series.get(0).getSamples()).containsExactly(sample(0, 8, 40));
    }

    // --- GROUPBY -----------------------------------------------------------------------------------------------------

    /**
     * Scenario D07: F3 GROUPBY grp REDUCE max with WITHLABELS: {@code isGrouped()}, {@code getKey()} null, {@code getGroup()} =
     * {@code grp=x}, {@code getReducer()} = the request's reducer, {@code getSources()} = {g1, g2} in any order, no
     * aggregations; the labels hold only {@code grp=x} (observed on 8.10.0), never {@code __reducer__} / {@code __source__}.
     */
    @Test
    void groupByModel() {

        groupPair();

        TsSeries<String> group = onlyGroup(redis.tsMRange(Range.unbounded(),
                new TsMRangeArgs().withLabels().groupBy("grp", TsReducerType.MAX), isolation()));

        assertThat(group.isGrouped()).isTrue();
        assertThat(group.getKey()).isNull();
        assertThat(group.getGroup()).isEqualTo("grp=x");
        assertThat(group.getReducer()).isSameAs(TsReducerType.MAX);
        assertThat(group.getAggregations()).isEmpty();
        assertThat(group.getSources()).containsExactlyInAnyOrder(G1, G2);
        assertThat(group.getLabels()).doesNotContainKeys("__reducer__", "__source__").containsExactly(entry("grp", "x"));
        assertThat(group.getSamples()).containsExactly(TsSample.of(1000, 3.0), TsSample.of(2000, 4.0), TsSample.of(3000, 5.0));
    }

    /**
     * Scenario D07: GROUPBY with one aggregation: two groups ({@code src=a}, {@code src=b}) by {@code src}, aggregation sum
     * bucket 10000 → (0, 6) and (0, 12); {@code getAggregations()} = [SUM], {@code getReducer()} = MIN.
     */
    @Test
    void groupByWithAggregation() {

        groupPair();

        List<TsSeries<String>> groups = redis.tsMRange(Range.unbounded(),
                new TsMRangeArgs().aggregation(10000, TsAggregationType.SUM).groupBy("src", TsReducerType.MIN), isolation());

        assertThat(groups).hasSize(2);
        Map<String, TsSeries<String>> byGroup = new LinkedHashMap<>();
        for (TsSeries<String> group : groups) {
            assertThat(group.isGrouped()).isTrue();
            assertThat(group.getAggregations()).containsExactly(TsAggregationType.SUM);
            assertThat(group.getReducer()).isSameAs(TsReducerType.MIN);
            byGroup.put(group.getGroup(), group);
        }
        assertThat(byGroup).containsOnlyKeys("src=a", "src=b");
        assertThat(byGroup.get("src=a").getSamples()).containsExactly(TsSample.of(0, 6.0));
        assertThat(byGroup.get("src=b").getSamples()).containsExactly(TsSample.of(0, 12.0));
    }

    /**
     * Scenario D08: GROUPBY sources. Without WITHLABELS the sources come only on RESP3 ({@code {g1, g2}}); the RESP2 subclass
     * overrides this test ({@code null}). With WITHLABELS they are {@code {g1, g2}} on both protocols.
     */
    @Test
    void groupBySources() {

        groupPair();

        TsSeries<String> withoutLabels = onlyGroup(
                redis.tsMRange(Range.unbounded(), new TsMRangeArgs().groupBy("grp", TsReducerType.SUM), isolation()));
        assertThat(withoutLabels.getSources()).containsExactlyInAnyOrder(G1, G2);
        assertThat(withoutLabels.getLabels()).isEmpty();

        assertGroupSourcesWithLabels();
    }

    protected void assertGroupSourcesWithLabels() {

        TsSeries<String> withLabels = onlyGroup(redis.tsMRevRange(Range.unbounded(),
                new TsMRangeArgs().withLabels().groupBy("grp", TsReducerType.SUM), isolation()));
        assertThat(withLabels.getSources()).containsExactlyInAnyOrder(G1, G2);
        assertThat(withLabels.getLabels()).containsExactly(entry("grp", "x"));
    }

    // --- TS.QUERYINDEX -----------------------------------------------------------------------------------------------

    /**
     * Scenario D11: F1 + {@code {ts}:f1b}: {@code sensor=temp} → [f1]; the isolation filter alone → both, in any order; no
     * match → empty list.
     */
    @Test
    void queryIndex() {

        simpleSeries();
        secondSeries();

        assertThat(redis.tsQueryIndex(isolation(), TsFilter.equal("sensor", "temp"))).containsExactly(F1);
        assertThat(redis.tsQueryIndex(isolation())).containsExactlyInAnyOrder(F1, F1B);
        assertThat(redis.tsQueryIndex(TsFilter.equal("t", testName + "-none"))).isEmpty();
        assertThat(redis.tsQueryIndex(isolation(), TsFilter.equal("sensor", "nope"))).isEmpty();
    }

    // --- TS.QUERYLABELS (Redis 8.10+) --------------------------------------------------------------------------------

    /**
     * Scenario D12 (Redis 8.10+): label names. {@code tsQueryLabels()} ⊇ {t, sensor, area, kind}; with
     * {@code equal(area,north)} → the names of F1 only (t, sensor, area); several filters are ANDed; no match → empty;
     * order-insensitive.
     */
    @Test
    @EnabledOnCommand("TS.QUERYLABELS")
    void queryLabelNames() {

        simpleSeries();
        secondSeries();
        redis.tsCreate(KEY, new TsCreateArgs().labels(labels("t", testName, "kind", "other")));

        assertThat(redis.tsQueryLabels()).contains("t", "sensor", "area", "kind").doesNotHaveDuplicates();
        assertThat(redis.tsQueryLabels(TsFilter.equal("area", "north"))).containsExactlyInAnyOrder("t", "sensor", "area");
        assertThat(redis.tsQueryLabels(isolation())).containsExactlyInAnyOrder("t", "sensor", "area", "kind");
        assertThat(redis.tsQueryLabels(isolation(), TsFilter.exists("kind"))).containsExactlyInAnyOrder("t", "kind");
        assertThat(redis.tsQueryLabels(TsFilter.equal("t", testName + "-none"))).isEmpty();
    }

    /**
     * Scenario D12 (Redis 8.10+): label values. {@code tsQueryLabelValues("sensor")} ⊇ {temp, hum}; with the isolation filter
     * exactly {temp, hum}; with {@code area=south} → [hum]; an unknown label → empty; names and values are case-sensitive
     * ({@code SENSOR} → empty, {@code sensor=TEMP} matches nothing); order-insensitive.
     */
    @Test
    @EnabledOnCommand("TS.QUERYLABELS")
    void queryLabelValues() {

        simpleSeries();
        secondSeries();

        assertThat(redis.tsQueryLabelValues("sensor")).contains("temp", "hum").doesNotHaveDuplicates();
        assertThat(redis.tsQueryLabelValues("sensor", isolation())).containsExactlyInAnyOrder("temp", "hum");
        assertThat(redis.tsQueryLabelValues("sensor", isolation(), TsFilter.equal("area", "south"))).containsExactly("hum");
        assertThat(redis.tsQueryLabelValues("area", TsFilter.in("sensor", "temp", "hum"))).containsExactlyInAnyOrder("north",
                "south");
        assertThat(redis.tsQueryLabelValues("nope")).isEmpty();
        assertThat(redis.tsQueryLabelValues("SENSOR")).isEmpty();
        assertThat(redis.tsQueryLabelValues("sensor", TsFilter.equal("sensor", "TEMP"))).isEmpty();
    }

    // --- NaN (Redis 8.6+) --------------------------------------------------------------------------------------------

    /**
     * Scenario H01 (MGET, MRANGE, Redis 8.6+): F7. MGET returns the latest sample (4000, NaN); MRANGE and MREVRANGE return the
     * stored NaN values.
     */
    @Test
    void nanLabelIndexReads() {

        assumeVersion("8.6");
        nanSeries();

        List<TsMGetValue<String>> latest = redis.tsMGet(isolation());
        assertThat(latest).hasSize(1);
        assertThat(latest.get(0).getSample().getTimestamp()).isEqualTo(4000);
        if (mgetReturnsNaN()) {
            assertThat(latest.get(0).getSample().getValue()).isNaN();
        }

        List<TsSeries<String>> series = redis.tsMRange(Range.unbounded(), isolation());
        assertThat(series).hasSize(1);
        assertThat(series.get(0).getSamples()).containsExactly(TsSample.of(1000, 1.0), TsSample.of(2000, Double.NaN),
                TsSample.of(3000, 3.0), TsSample.of(4000, Double.NaN));
        assertThat(redis.tsMRevRange(Range.unbounded(), isolation()).get(0).getSamples().get(0))
                .isEqualTo(TsSample.of(4000, Double.NaN));
    }

    // --- client-side validation through the API ----------------------------------------------------------------------

    /**
     * Scenario A13 (filters), through the API of every flavor and topology: no filters, {@code null} filters, {@code null}
     * range, arguments or label, and an empty QUERYLABELS filter array throw {@link IllegalArgumentException}.
     */
    @Test
    void labelIndexReadsRejectInvalidArgumentsThroughTheApi() {

        assertThatThrownBy(() -> redis.tsMGet()).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMGet((TsFilter) null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMGet(isolation(), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMGet(new TsMGetArgs())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMGet(null, isolation())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsQueryIndex()).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsQueryIndex((TsFilter) null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMRange(Range.unbounded())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMRange(null, isolation())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMRange(Range.unbounded(), null, isolation()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMRevRange(Range.unbounded(), new TsMRangeArgs()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMRevRange(Range.unbounded(), (TsFilter) null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsMRange(Range.unbounded(), new TsMRangeArgs().empty(), isolation()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsQueryLabels(new TsFilter[0])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsQueryLabels((TsFilter) null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsQueryLabelValues(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsQueryLabelValues("sensor", new TsFilter[0]))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsQueryLabelValues("", isolation())).isInstanceOf(IllegalArgumentException.class);
    }

    // --- TS.NRANGE / TS.NREVRANGE (Redis 8.10+) ----------------------------------------------------------------------

    protected static final String N1 = "{ts}:n1";

    protected static final String N2 = "{ts}:n2";

    protected static final List<Integer> ONE_EACH = Arrays.asList(1, 1);

    /**
     * Fixture F6 {@code nrangeFlow}: {@code {ts}:n1} (0, 1), (5, 2), (10, 100); {@code {ts}:n2} (0, 3), (5, 27), (12, 50).
     */
    protected void nrangeFlow() {
        redis.tsCreate(N1, new TsCreateArgs().label("t", testName));
        redis.tsCreate(N2, new TsCreateArgs().label("t", testName));
        redis.tsAdd(N1, 0L, 1.0);
        redis.tsAdd(N1, 5L, 2.0);
        redis.tsAdd(N1, 10L, 100.0);
        redis.tsAdd(N2, 0L, 3.0);
        redis.tsAdd(N2, 5L, 27.0);
        redis.tsAdd(N2, 12L, 50.0);
    }

    protected static TsNRangeRow row(long timestamp, List<Integer> columnCounts, Double... values) {
        return TsNRangeRow.of(timestamp, Arrays.asList(values), columnCounts);
    }

    @SafeVarargs
    protected static List<List<TsAggregation>> perKey(List<TsAggregation>... lists) {
        return Arrays.asList(lists);
    }

    protected static List<TsAggregation> aggs(TsAggregation... aggregations) {
        return Arrays.asList(aggregations);
    }

    /**
     * Scenario E01 (Redis 8.10+): F6 raw pivot over keys n1, n2: one row per distinct timestamp, ascending, values in key
     * order, NaN where a key has no sample at that timestamp (verified on 8.10.0: {@code 0 [1 3], 5 [2 27], 10 [100 NaN],
     * 12 [NaN 50]}). The list overload and the two-key overload return the same rows.
     */
    @Test
    @EnabledOnCommand("TS.NRANGE")
    void nrangeRawPivot() {

        nrangeFlow();

        List<TsNRangeRow> rows = redis.tsNRange(N1, N2, Range.unbounded());

        assertThat(rows).containsExactly(row(0, ONE_EACH, 1.0, 3.0), row(5, ONE_EACH, 2.0, 27.0),
                row(10, ONE_EACH, 100.0, Double.NaN), row(12, ONE_EACH, Double.NaN, 50.0));
        assertThat(rows.get(2).getValues(0)).containsExactly(100.0);
        assertThat(rows.get(2).getValues(1).get(0)).isNaN();
        assertThat(rows.get(3).getValues(0).get(0)).isNaN();
        assertThat(redis.tsNRange(Arrays.asList(N1, N2), Range.unbounded())).isEqualTo(rows);
        assertThat(redis.tsNRange(Arrays.asList(N1, N2), Range.unbounded(), new TsNRangeArgs())).isEqualTo(rows);
    }

    /**
     * Scenario E01 (Redis 8.10+): the key order sets the column order: keys n2, n1 swap the values; a single key gives
     * one-column rows.
     */
    @Test
    @EnabledOnCommand("TS.NRANGE")
    void nrangeKeyOrderSetsColumnOrder() {

        nrangeFlow();

        assertThat(redis.tsNRange(N2, N1, Range.unbounded())).containsExactly(row(0, ONE_EACH, 3.0, 1.0),
                row(5, ONE_EACH, 27.0, 2.0), row(10, ONE_EACH, Double.NaN, 100.0), row(12, ONE_EACH, 50.0, Double.NaN));

        List<Integer> one = Collections.singletonList(1);
        assertThat(redis.tsNRange(Collections.singletonList(N1), Range.unbounded())).containsExactly(row(0, one, 1.0),
                row(5, one, 2.0), row(10, one, 100.0));
    }

    /**
     * Scenario E04 (Redis 8.10+): F6 {@code AGGREGATION sum sum,count 10} over n1, n2 → {@code [[0,[3,30,2]],[10,[100,50,1]]]}
     * (verified on 8.10.0, the same on RESP2 and RESP3; this test runs on both through the RESP2 subclass);
     * {@code getValues(1)} of row 2 = [50, 1].
     */
    @Test
    @EnabledOnCommand("TS.NRANGE")
    void nrangeSeveralAggregationsPerKey() {

        nrangeFlow();
        List<Integer> flow = Arrays.asList(1, 2);

        List<TsNRangeRow> rows = redis.tsNRange(Arrays.asList(N1, N2), Range.unbounded(), new TsNRangeArgs().aggregation(10,
                perKey(aggs(TsAggregationType.SUM), aggs(TsAggregationType.SUM, TsAggregationType.COUNT))));

        assertThat(rows).containsExactly(row(0, flow, 3.0, 30.0, 2.0), row(10, flow, 100.0, 50.0, 1.0));
        assertThat(rows.get(1).getValues(1)).containsExactly(50.0, 1.0);
        assertThat(rows.get(1).getValues(0)).containsExactly(100.0);
        assertThat(rows.get(0).getValues()).containsExactly(3.0, 30.0, 2.0);
    }

    /**
     * Scenario E05 (Redis 8.10+): the same key twice gets separate columns: raw n1, n1 → [1, 1], [2, 2], [100, 100];
     * {@code AGGREGATION sum max 10} over n1, n1 → bucket 0 [3, 2], bucket 10 [100, 100] (verified on 8.10.0).
     */
    @Test
    @EnabledOnCommand("TS.NRANGE")
    void nrangeSameKeyTwice() {

        nrangeFlow();

        assertThat(redis.tsNRange(N1, N1, Range.unbounded())).containsExactly(row(0, ONE_EACH, 1.0, 1.0),
                row(5, ONE_EACH, 2.0, 2.0), row(10, ONE_EACH, 100.0, 100.0));

        List<TsNRangeRow> aggregated = redis.tsNRange(Arrays.asList(N1, N1), Range.unbounded(),
                new TsNRangeArgs().aggregation(10, perKey(aggs(TsAggregationType.SUM), aggs(TsAggregationType.MAX))));
        assertThat(aggregated).containsExactly(row(0, ONE_EACH, 3.0, 2.0), row(10, ONE_EACH, 100.0, 100.0));
        assertThat(aggregated.get(0).getValues(1)).containsExactly(2.0);
    }

    /**
     * Scenario E06 (Redis 8.10+): {@code aggregationForEachKey(10, sum, count)} returns the same rows as the explicitly
     * repeated list {@code sum,count sum,count}: bucket 0 → [3, 2, 30, 2], bucket 10 → [100, 1, 50, 1] (verified on 8.10.0).
     */
    @Test
    @EnabledOnCommand("TS.NRANGE")
    void nrangeAggregationForEachKey() {

        nrangeFlow();
        List<Integer> twoEach = Arrays.asList(2, 2);

        List<TsNRangeRow> forEach = redis.tsNRange(N1, N2, Range.unbounded(),
                new TsNRangeArgs().aggregationForEachKey(10, TsAggregationType.SUM, TsAggregationType.COUNT));
        List<TsNRangeRow> explicit = redis.tsNRange(N1, N2, Range.unbounded(),
                new TsNRangeArgs().aggregation(10, perKey(aggs(TsAggregationType.SUM, TsAggregationType.COUNT),
                        aggs(TsAggregationType.SUM, TsAggregationType.COUNT))));

        assertThat(forEach).containsExactly(row(0, twoEach, 3.0, 2.0, 30.0, 2.0), row(10, twoEach, 100.0, 1.0, 50.0, 1.0));
        assertThat(forEach).isEqualTo(explicit);
        assertThat(forEach.get(1).getValues(1)).containsExactly(50.0, 1.0);
    }

    /**
     * Scenario A13 (NRANGE) and A16, through the API of every flavor and topology: an empty key list, a {@code null} key, range
     * or arguments, a spec count different from the key count, and EMPTY without an aggregation throw
     * {@link IllegalArgumentException}; nothing is sent, so the test needs no server support for TS.NRANGE.
     */
    @Test
    void nrangeRejectsInvalidArgumentsThroughTheApi() {

        List<String> empty = Collections.emptyList();
        TsNRangeArgs two = new TsNRangeArgs().aggregation(10, perKey(aggs(TsAggregationType.SUM), aggs(TsAggregationType.MAX)));

        assertThatThrownBy(() -> redis.tsNRange(empty, Range.unbounded())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRevRange(empty, Range.unbounded(), new TsNRangeArgs()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRange((List<String>) null, Range.unbounded()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRange(Arrays.asList(N1, null), Range.unbounded()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRange(N1, null, Range.unbounded())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRevRange(null, N2, Range.unbounded())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRange(N1, N2, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRange(N1, N2, Range.unbounded(), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRange(Arrays.asList(N1, N2, N1), Range.unbounded(), two))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRevRange(Collections.singletonList(N1), Range.unbounded(), two))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRange(N1, N2, Range.unbounded(), new TsNRangeArgs().empty()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> redis.tsNRange(N1, N2, Range.from(Boundary.excluding(Long.MAX_VALUE), Boundary.unbounded())))
                .isInstanceOf(IllegalArgumentException.class);
    }

}
