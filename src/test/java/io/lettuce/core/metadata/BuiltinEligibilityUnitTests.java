/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.lettuce.core.protocol.CommandKeyword;
import io.lettuce.core.protocol.CommandType;
import io.lettuce.core.protocol.ProtocolKeyword;

/**
 * Unit tests for {@link BuiltinEligibility}.
 */
@Tag(UNIT_TEST)
class BuiltinEligibilityUnitTests {

    private static final CommandInvocation INVOCATION = new CommandInvocationImpl(CommandType.GET, null, null);

    private final EligibilityAlgorithm algorithm = EligibilityAlgorithm.builtin();

    private final CommandMetadataSource source = CommandMetadataSource.builtin();

    @Test
    void shouldAcceptReadOnlyCommandWithKeyArguments() {
        assertThat(algorithm.isEligible(record(set("readonly", "fast"), set(), true), INVOCATION)).isTrue();
    }

    @Test
    void shouldAcceptTipsThatDoNotConcernCaching() {

        Set<String> tips = set("request_policy:multi_shard", "response_policy:agg_sum", "nondeterministic_output_order");

        assertThat(algorithm.isEligible(record(set("readonly"), tips, true), INVOCATION)).isTrue();
    }

    @Test
    void shouldRejectMissingRecord() {
        assertThat(algorithm.isEligible(null, INVOCATION)).isFalse();
    }

    @Test
    void shouldRejectCommandWithoutReadOnlyFlag() {
        assertThat(algorithm.isEligible(record(set("write", "fast"), set(), true), INVOCATION)).isFalse();
    }

    @Test
    void shouldRejectCommandWithoutKeyArguments() {
        assertThat(algorithm.isEligible(record(set("readonly"), set(), false), INVOCATION)).isFalse();
    }

    @Test
    void shouldRejectNondeterministicOutput() {
        assertThat(algorithm.isEligible(record(set("readonly"), set("nondeterministic_output"), true), INVOCATION)).isFalse();
    }

    @Test
    void shouldRejectScriptRunner() {
        assertThat(algorithm.isEligible(record(set("readonly", "script_runner"), set(), true), INVOCATION)).isFalse();
    }

    @Test
    void shouldRejectBlockingCommand() {
        assertThat(algorithm.isEligible(record(set("readonly", "blocking"), set(), true), INVOCATION)).isFalse();
    }

    @Test
    void shouldRejectDontCacheEvenIfEveryOtherRuleMatches() {
        assertThat(algorithm.isEligible(record(set("readonly", "fast"), set("dont_cache"), true), INVOCATION)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "GET", "MGET", "EXISTS", "HGETALL", "LRANGE", "ZUNION", "SINTERCARD", "TS.GET", "BF.EXISTS",
            "JSON.GET" })
    void shouldAcceptBuiltinCommand(String command) {
        assertThat(algorithm.isEligible(source.resolve(keyword(command), null), INVOCATION)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "KEYS", "XPENDING", "EVAL_RO", "EVALSHA_RO", "FCALL_RO", "TOUCH", "XREADGROUP", "XREAD", "TTL",
            "RANDOMKEY", "SET", "OBJECT", "UNKNOWN.MODULE" })
    void shouldRejectBuiltinCommand(String command) {
        assertThat(algorithm.isEligible(source.resolve(keyword(command), null), INVOCATION)).isFalse();
    }

    @Test
    void shouldDecideOnSubcommandRecord() {

        assertThat(algorithm.isEligible(source.resolve(CommandType.MEMORY, CommandKeyword.USAGE), INVOCATION)).isTrue();
        assertThat(algorithm.isEligible(source.resolve(CommandType.OBJECT, CommandKeyword.ENCODING), INVOCATION)).isFalse();
    }

    @Test
    void shouldReturnSameVerdictForSameRecord() {

        CommandMetadata eligible = record(set("readonly"), set(), true);
        CommandMetadata ineligible = record(set("write"), set(), true);

        for (int i = 0; i < 3; i++) {
            assertThat(algorithm.isEligible(eligible, INVOCATION)).isTrue();
            assertThat(algorithm.isEligible(ineligible, INVOCATION)).isFalse();
        }
    }

    @Test
    void shouldDecideOnEachRecordInstance() {

        assertThat(algorithm.isEligible(record(set("readonly"), set(), true), INVOCATION)).isTrue();
        assertThat(algorithm.isEligible(record(set("readonly"), set("dont_cache"), true), INVOCATION)).isFalse();
    }

    private static CommandMetadata record(Set<String> flags, Set<String> tips, boolean keyArguments) {
        return new CommandMetadata("TEST", null, flags, tips, keyArguments);
    }

    private static Set<String> set(String... values) {

        if (values.length == 0) {
            return Collections.emptySet();
        }

        return new HashSet<>(Arrays.asList(values));
    }

    private static ProtocolKeyword keyword(String name) {

        return new ProtocolKeyword() {

            @Override
            public byte[] getBytes() {
                return name.getBytes(StandardCharsets.US_ASCII);
            }

            @Override
            public String toString() {
                return name;
            }

        };
    }

}
