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

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.protocol.CommandKeyword;
import io.lettuce.core.protocol.CommandType;
import io.lettuce.core.protocol.ProtocolKeyword;

/**
 * Unit tests for {@link BuiltinCommandMetadataSource}.
 */
@Tag(UNIT_TEST)
class BuiltinCommandMetadataSourceUnitTests {

    private final CommandMetadataSource source = CommandMetadataSource.builtin();

    @Test
    void shouldResolveCommand() {

        CommandMetadata metadata = source.resolve(CommandType.GET, null);

        assertThat(metadata.getCommand()).isEqualTo("GET");
        assertThat(metadata.getFlags()).containsExactlyInAnyOrder("readonly", "fast");
        assertThat(metadata.getTips()).isEmpty();
        assertThat(metadata.hasKeyArguments()).isTrue();
    }

    @Test
    void shouldResolveTips() {

        CommandMetadata metadata = source.resolve(CommandType.EXISTS, null);

        assertThat(metadata.getTip("request_policy")).isEqualTo("multi_shard");
        assertThat(metadata.getTip("response_policy")).isEqualTo("agg_sum");
    }

    @Test
    void shouldResolveKeylessCommand() {

        CommandMetadata metadata = source.resolve(CommandType.KEYS, null);

        assertThat(metadata.hasFlags("readonly")).isTrue();
        assertThat(metadata.hasKeyArguments()).isFalse();
    }

    @Test
    void shouldResolveCommandWithKeysAtVariablePositions() {

        assertThat(source.resolve(CommandType.ZUNION, null).hasKeyArguments()).isTrue();
        assertThat(source.resolve(CommandType.SINTERCARD, null).hasKeyArguments()).isTrue();
    }

    @Test
    void shouldResolveSubcommand() {

        CommandMetadata metadata = source.resolve(CommandType.OBJECT, CommandKeyword.ENCODING);

        assertThat(metadata.getCommand()).isEqualTo("OBJECT");
        assertThat(metadata.getSubcommand()).isEqualTo("ENCODING");
        assertThat(metadata.hasFlags("readonly")).isTrue();
        assertThat(metadata.hasTips("nondeterministic_output")).isTrue();
    }

    @Test
    void shouldResolveContainerCommandWithoutSubcommand() {

        CommandMetadata metadata = source.resolve(CommandType.OBJECT, null);

        assertThat(metadata.getCommand()).isEqualTo("OBJECT");
        assertThat(metadata.getFlags()).isEmpty();
    }

    @Test
    void shouldFallBackToCommandIfKeywordIsNoSubcommand() {

        CommandMetadata metadata = source.resolve(CommandType.XREAD, CommandKeyword.COUNT);

        assertThat(metadata.getCommand()).isEqualTo("XREAD");
        assertThat(metadata).isSameAs(source.resolve(CommandType.XREAD, null));
    }

    @Test
    void shouldFallBackToContainerCommandIfSubcommandIsUnknown() {

        CommandMetadata metadata = source.resolve(CommandType.OBJECT, CommandKeyword.COUNT);

        assertThat(metadata.getCommand()).isEqualTo("OBJECT");
    }

    @Test
    void shouldResolveModuleCommand() {

        CommandMetadata metadata = source.resolve(CommandType.JSON_GET, null);

        assertThat(metadata.getCommand()).isEqualTo("JSON.GET");
        assertThat(metadata.hasFlags("module")).isTrue();
        assertThat(metadata.hasKeyArguments()).isTrue();
    }

    @Test
    void shouldResolveCustomKeywordsByTheirBytes() {

        assertThat(source.resolve(keyword("GET"), null)).isSameAs(source.resolve(CommandType.GET, null));
        assertThat(source.resolve(keyword("OBJECT"), keyword("ENCODING")))
                .isSameAs(source.resolve(CommandType.OBJECT, CommandKeyword.ENCODING));
        assertThat(source.resolve(CommandType.OBJECT, keyword("ENCODING")))
                .isSameAs(source.resolve(CommandType.OBJECT, CommandKeyword.ENCODING));
    }

    @Test
    void shouldNotResolveKeywordWithOtherBytes() {
        assertThat(source.resolve(keyword("get"), null)).isNull();
    }

    @Test
    void shouldResolveCommandWithoutBuiltinCommandType() {

        CommandMetadata metadata = source.resolve(keyword("CF.COMPACT"), null);

        assertThat(metadata.getCommand()).isEqualTo("CF.COMPACT");
    }

    @Test
    void shouldReturnSameInstancePerCommand() {

        assertThat(source.resolve(CommandType.GET, null)).isSameAs(source.resolve(CommandType.GET, null));
        assertThat(source.resolve(CommandType.OBJECT, CommandKeyword.ENCODING))
                .isSameAs(source.resolve(CommandType.OBJECT, CommandKeyword.ENCODING));
    }

    @Test
    void shouldReturnNullForUnknownCommand() {

        assertThat(source.resolve(keyword("UNKNOWN.MODULE"), null)).isNull();
        assertThat(source.resolve(keyword("UNKNOWN.MODULE"), CommandKeyword.COUNT)).isNull();
        assertThat(source.resolve(null, null)).isNull();
    }

    @Test
    void shouldMarkTouchAsDontCache() {
        assertThat(source.resolve(CommandType.TOUCH, null).hasTips("dont_cache")).isTrue();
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
