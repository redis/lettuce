/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link CommandMetadata}.
 */
@Tag(UNIT_TEST)
class CommandMetadataUnitTests {

    @Test
    void shouldExposeNameFlagsTipsAndKeyArguments() {

        CommandMetadata metadata = new CommandMetadata("EXISTS", null, set("readonly", "fast"),
                set("request_policy:multi_shard", "response_policy:agg_sum"), true);

        assertThat(metadata.getCommand()).isEqualTo("EXISTS");
        assertThat(metadata.getSubcommand()).isNull();
        assertThat(metadata.getFlags()).containsExactlyInAnyOrder("readonly", "fast");
        assertThat(metadata.getTips()).containsExactlyInAnyOrder("request_policy:multi_shard", "response_policy:agg_sum");
        assertThat(metadata.hasKeyArguments()).isTrue();
    }

    @Test
    void shouldNormalizeNameFlagsAndTips() {

        CommandMetadata metadata = new CommandMetadata("memory", "usage", set("ReadOnly"), set("Dont_Cache"), false);

        assertThat(metadata.getCommand()).isEqualTo("MEMORY");
        assertThat(metadata.getSubcommand()).isEqualTo("USAGE");
        assertThat(metadata.hasFlags("readonly")).isTrue();
        assertThat(metadata.hasTips("dont_cache")).isTrue();
        assertThat(metadata.hasKeyArguments()).isFalse();
    }

    @Test
    void shouldAnswerFlags() {

        CommandMetadata metadata = new CommandMetadata("GET", null, set("readonly", "fast"), Collections.emptySet(), true);

        assertThat(metadata.hasFlags("readonly")).isTrue();
        assertThat(metadata.hasFlags("fast")).isTrue();
        assertThat(metadata.hasFlags("write")).isFalse();
        assertThat(metadata.hasFlags(null)).isFalse();
    }

    @Test
    void shouldAnswerTipsWithAndWithoutValue() {

        CommandMetadata metadata = new CommandMetadata("RANDOMKEY", null, set("readonly"),
                set("request_policy:all_shards", "response_policy:special", "nondeterministic_output"), false);

        assertThat(metadata.hasTips("nondeterministic_output")).isTrue();
        assertThat(metadata.hasTips("request_policy")).isTrue();
        assertThat(metadata.hasTips("request_policy:all_shards")).isTrue();
        assertThat(metadata.hasTips("dont_cache")).isFalse();
        assertThat(metadata.hasTips(null)).isFalse();

        assertThat(metadata.getTip("request_policy")).isEqualTo("all_shards");
        assertThat(metadata.getTip("response_policy")).isEqualTo("special");
    }

    @Test
    void shouldReturnNoValueForTipWithoutValueOrMissingTip() {

        CommandMetadata metadata = new CommandMetadata("KEYS", null, set("readonly"),
                set("request_policy:all_shards", "nondeterministic_output_order"), false);

        assertThat(metadata.getTip("nondeterministic_output_order")).isNull();
        assertThat(metadata.getTip("dont_cache")).isNull();
        assertThat(metadata.getTip(null)).isNull();
    }

    @Test
    void shouldNotMatchTipByPrefix() {

        CommandMetadata metadata = new CommandMetadata("KEYS", null, set("readonly"), set("nondeterministic_output_order"),
                false);

        assertThat(metadata.hasTips("nondeterministic_output")).isFalse();
        assertThat(metadata.getTip("nondeterministic_output")).isNull();
    }

    @Test
    void shouldBeImmutable() {

        Set<String> flags = set("readonly");
        Set<String> tips = set("dont_cache");
        CommandMetadata metadata = new CommandMetadata("TOUCH", null, flags, tips, true);

        flags.add("write");
        tips.clear();

        assertThat(metadata.getFlags()).containsExactly("readonly");
        assertThat(metadata.getTips()).containsExactly("dont_cache");
        assertThatThrownBy(() -> metadata.getFlags().add("write")).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> metadata.getTips().add("write")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void shouldCompareByIdentity() {

        CommandMetadata first = new CommandMetadata("GET", null, set("readonly"), Collections.emptySet(), true);
        CommandMetadata second = new CommandMetadata("GET", null, set("readonly"), Collections.emptySet(), true);

        assertThat(first).isEqualTo(first).isNotEqualTo(second);
    }

    @Test
    void shouldRejectIncompleteRecords() {

        Set<String> none = Collections.emptySet();

        assertThatThrownBy(() -> new CommandMetadata(null, null, none, none, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CommandMetadata("", null, none, none, true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CommandMetadata("GET", null, null, none, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CommandMetadata("GET", null, none, null, true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CommandMetadata("GET", null, set((String) null), none, true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

}
