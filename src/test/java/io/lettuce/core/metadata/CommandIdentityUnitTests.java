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
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.protocol.CommandKeyword;
import io.lettuce.core.protocol.CommandType;
import io.lettuce.core.protocol.ProtocolKeyword;

/**
 * Unit tests for {@link CommandIdentity}.
 */
@Tag(UNIT_TEST)
class CommandIdentityUnitTests {

    @Test
    void shouldBeEqualForSameConstants() {

        CommandIdentity first = new CommandIdentity(CommandType.OBJECT, CommandKeyword.ENCODING);
        CommandIdentity second = new CommandIdentity(CommandType.OBJECT, CommandKeyword.ENCODING);

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    }

    @Test
    void shouldBeEqualForCommandWithoutSubcommand() {

        CommandIdentity first = new CommandIdentity(CommandType.GET, null);
        CommandIdentity second = new CommandIdentity(CommandType.GET, null);

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    }

    @Test
    void shouldNotBeEqualForDifferentConstants() {

        assertThat(new CommandIdentity(CommandType.GET, null)).isNotEqualTo(new CommandIdentity(CommandType.SET, null));
        assertThat(new CommandIdentity(CommandType.OBJECT, CommandKeyword.ENCODING))
                .isNotEqualTo(new CommandIdentity(CommandType.OBJECT, CommandKeyword.FREQ));
    }

    @Test
    void shouldNotBeEqualIfOnlyOneHasSubcommand() {

        CommandIdentity command = new CommandIdentity(CommandType.OBJECT, null);
        CommandIdentity subcommand = new CommandIdentity(CommandType.OBJECT, CommandKeyword.ENCODING);

        assertThat(command).isNotEqualTo(subcommand);
        assertThat(subcommand).isNotEqualTo(command);
    }

    @Test
    void shouldBeEqualToOtherKeywordTypeWithSameBytes() {

        CommandIdentity constants = new CommandIdentity(CommandType.OBJECT, CommandKeyword.ENCODING);
        CommandIdentity custom = new CommandIdentity(keyword("OBJECT"), keyword("ENCODING"));
        CommandIdentity mixed = new CommandIdentity(CommandType.OBJECT, keyword("ENCODING"));

        assertThat(custom).isEqualTo(constants).hasSameHashCodeAs(constants);
        assertThat(constants).isEqualTo(custom);
        assertThat(mixed).isEqualTo(constants).hasSameHashCodeAs(constants);
        assertThat(constants).isEqualTo(mixed);
    }

    @Test
    void shouldBeEqualForCustomKeywordsWithSameBytes() {

        CommandIdentity first = new CommandIdentity(keyword("UNKNOWN.MODULE"), keyword("SUB"));
        CommandIdentity second = new CommandIdentity(keyword("UNKNOWN.MODULE"), keyword("SUB"));

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    }

    @Test
    void shouldNotBeEqualForOtherBytes() {

        assertThat(new CommandIdentity(keyword("get"), null)).isNotEqualTo(new CommandIdentity(CommandType.GET, null));
        assertThat(new CommandIdentity(keyword("GETX"), null)).isNotEqualTo(new CommandIdentity(CommandType.GET, null));
        assertThat(new CommandIdentity(keyword("A"), keyword("B")))
                .isNotEqualTo(new CommandIdentity(keyword("A"), keyword("C")));
    }

    @Test
    void shouldBeEqualAcrossCommandTypeAndCommandKeyword() {

        int checked = 0;

        for (CommandType type : CommandType.values()) {
            for (CommandKeyword keyword : CommandKeyword.values()) {

                if (!type.toString().equals(keyword.toString())) {
                    continue;
                }

                CommandIdentity first = new CommandIdentity(CommandType.OBJECT, type);
                CommandIdentity second = new CommandIdentity(CommandType.OBJECT, keyword);

                assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
                assertThat(second).isEqualTo(first);
                checked++;
            }
        }

        assertThat(checked).isPositive();
    }

    @Test
    void shouldCreateIdentityOfCommandName() {

        assertThat(CommandIdentity.of("GET", null)).isEqualTo(new CommandIdentity(CommandType.GET, null));
        assertThat(CommandIdentity.of("JSON.GET", null)).isEqualTo(new CommandIdentity(CommandType.JSON_GET, null));
        assertThat(CommandIdentity.of("UNKNOWN.MODULE", null)).isEqualTo(new CommandIdentity(keyword("UNKNOWN.MODULE"), null));
    }

    @Test
    void shouldCreateIdentityOfSubcommandName() {

        assertThat(CommandIdentity.of("OBJECT", "ENCODING"))
                .isEqualTo(new CommandIdentity(CommandType.OBJECT, CommandKeyword.ENCODING));
        assertThat(CommandIdentity.of("UNKNOWN.MODULE", "SUB"))
                .isEqualTo(new CommandIdentity(keyword("UNKNOWN.MODULE"), keyword("SUB")));
        assertThat(CommandIdentity.of("OBJECT", "ENCODING")).hasToString("OBJECT|ENCODING");
    }

    /**
     * {@link CommandIdentity} treats two constants of the same enum as different without comparing their bytes.
     */
    @Test
    void constantsOfOneEnumShouldHaveDistinctBytes() {

        Set<String> types = new HashSet<>();

        for (CommandType type : CommandType.values()) {
            assertThat(types.add(new String(type.getBytes(), StandardCharsets.US_ASCII))).as(type.name()).isTrue();
        }

        Set<String> keywords = new HashSet<>();

        for (CommandKeyword keyword : CommandKeyword.values()) {
            assertThat(keywords.add(new String(keyword.getBytes(), StandardCharsets.US_ASCII))).as(keyword.name()).isTrue();
        }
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
