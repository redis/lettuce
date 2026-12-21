/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import io.lettuce.core.protocol.CommandKeyword;
import io.lettuce.core.protocol.CommandType;
import io.lettuce.core.protocol.ProtocolKeyword;

/**
 * The identity of a command: its command keyword and, optionally, its subcommand keyword. Two identities are equal if their
 * keywords have the same bytes, whatever the type of the keywords.
 * <p>
 * {@link CommandType} and {@link CommandKeyword} constants are compared and hashed without reading their bytes: each constant
 * has a precomputed hash, the same constant is equal to itself, and two constants of the same enum are never equal. Every other
 * pair of keywords is compared by its bytes.
 */
final class CommandIdentity {

    private static final int[] COMMAND_TYPE_HASHES = hashes(CommandType.values());

    private static final int[] COMMAND_KEYWORD_HASHES = hashes(CommandKeyword.values());

    private final ProtocolKeyword command;

    private final ProtocolKeyword subcommand;

    // Computed on the first call of hashCode(). Zero means not computed yet.
    private int hash;

    /**
     * Create a new identity.
     *
     * @param command the command keyword, must not be {@code null}.
     * @param subcommand the subcommand keyword, can be {@code null}.
     */
    CommandIdentity(ProtocolKeyword command, ProtocolKeyword subcommand) {

        this.command = command;
        this.subcommand = subcommand;
    }

    /**
     * Create the identity of a command name and, optionally, a subcommand name. The keywords of the identity are
     * {@link CommandType} and {@link CommandKeyword} constants where a constant with the same name exists.
     *
     * @param command the command name, must not be {@code null}.
     * @param subcommand the subcommand name, can be {@code null}.
     * @return the identity.
     */
    static CommandIdentity of(String command, String subcommand) {
        return new CommandIdentity(Keywords.command(command), subcommand == null ? null : Keywords.subcommand(subcommand));
    }

    @Override
    public boolean equals(Object o) {

        if (this == o) {
            return true;
        }

        if (!(o instanceof CommandIdentity)) {
            return false;
        }

        CommandIdentity other = (CommandIdentity) o;

        return sameBytes(command, other.command) && sameBytes(subcommand, other.subcommand);
    }

    @Override
    public int hashCode() {

        int h = hash;

        if (h == 0) {
            h = 31 * hash(command) + (subcommand == null ? 0 : hash(subcommand));
            hash = h;
        }

        return h;
    }

    @Override
    public String toString() {
        return subcommand == null ? command.toString() : command + "|" + subcommand;
    }

    private static int hash(ProtocolKeyword keyword) {

        if (keyword instanceof CommandType) {
            return COMMAND_TYPE_HASHES[((CommandType) keyword).ordinal()];
        }

        if (keyword instanceof CommandKeyword) {
            return COMMAND_KEYWORD_HASHES[((CommandKeyword) keyword).ordinal()];
        }

        return Arrays.hashCode(keyword.getBytes());
    }

    private static boolean sameBytes(ProtocolKeyword first, ProtocolKeyword second) {

        if (first == second) {
            return true;
        }

        if (first == null || second == null) {
            return false;
        }

        if (first instanceof CommandType && second instanceof CommandType) {
            return false;
        }

        if (first instanceof CommandKeyword && second instanceof CommandKeyword) {
            return false;
        }

        return Arrays.equals(first.getBytes(), second.getBytes());
    }

    private static int[] hashes(ProtocolKeyword[] constants) {

        int[] hashes = new int[constants.length];

        for (int i = 0; i < constants.length; i++) {
            hashes[i] = Arrays.hashCode(constants[i].getBytes());
        }

        return hashes;
    }

    /**
     * Maps a name to the keyword an identity keeps for it.
     */
    private static class Keywords {

        private static final Map<String, ProtocolKeyword> COMMAND_TYPES = byName(CommandType.values());

        private static final Map<String, ProtocolKeyword> COMMAND_KEYWORDS = byName(CommandKeyword.values());

        static ProtocolKeyword command(String name) {
            return find(name, COMMAND_TYPES, COMMAND_KEYWORDS);
        }

        static ProtocolKeyword subcommand(String name) {
            return find(name, COMMAND_KEYWORDS, COMMAND_TYPES);
        }

        private static ProtocolKeyword find(String name, Map<String, ProtocolKeyword> first,
                Map<String, ProtocolKeyword> second) {

            ProtocolKeyword keyword = first.get(name);

            if (keyword == null) {
                keyword = second.get(name);
            }

            return keyword != null ? keyword : new NamedKeyword(name);
        }

        private static Map<String, ProtocolKeyword> byName(ProtocolKeyword[] constants) {

            Map<String, ProtocolKeyword> keywords = new HashMap<>(constants.length * 2);

            for (ProtocolKeyword constant : constants) {
                keywords.put(constant.toString(), constant);
            }

            return keywords;
        }

    }

    /**
     * A keyword that is neither a {@link CommandType} nor a {@link CommandKeyword} constant.
     */
    private static class NamedKeyword implements ProtocolKeyword {

        private final String name;

        private final byte[] bytes;

        NamedKeyword(String name) {
            this.name = name;
            this.bytes = name.getBytes(StandardCharsets.US_ASCII);
        }

        @Override
        public byte[] getBytes() {
            return bytes;
        }

        @Override
        public String toString() {
            return name;
        }

    }

}
