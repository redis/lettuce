/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.lettuce.core.internal.LettuceAssert;

/**
 * The metadata record of one Redis command, as the {@code COMMAND} reply of a server describes it: its command name, its flags,
 * its tips and whether it takes key arguments. A subcommand has a record of its own, which also carries the subcommand name.
 * <p>
 * A record is immutable. Two records are equal only if they are the same instance.
 *
 * @since 8.0
 */
public final class CommandMetadata {

    private final String command;

    private final String subcommand;

    private final Set<String> flags;

    private final Set<String> tips;

    private final boolean keyArguments;

    // The tip values looked up so far, by tip name. An empty Optional is a tip that is missing or carries no value.
    private final Map<String, Optional<String>> tipValues = new ConcurrentHashMap<>();

    /**
     * Create a new record. The command and subcommand names are kept in upper case, flags and tips in lower case.
     *
     * @param command the command name, must not be empty.
     * @param subcommand the subcommand name, {@code null} if the record is not of a subcommand.
     * @param flags the command flags, such as {@code readonly}; must not be {@code null}.
     * @param tips the command tips, such as {@code nondeterministic_output} or {@code request_policy:all_shards}; must not be
     *        {@code null}.
     * @param keyArguments whether the command takes at least one key argument.
     */
    public CommandMetadata(String command, String subcommand, Set<String> flags, Set<String> tips, boolean keyArguments) {

        LettuceAssert.notEmpty(command, "Command must not be empty");
        LettuceAssert.notNull(flags, "Flags must not be null");
        LettuceAssert.notNull(tips, "Tips must not be null");

        this.command = command.toUpperCase(Locale.ROOT);
        this.subcommand = subcommand == null ? null : subcommand.toUpperCase(Locale.ROOT);
        this.flags = normalize(flags);
        this.tips = normalize(tips);
        this.keyArguments = keyArguments;
    }

    private static Set<String> normalize(Set<String> values) {

        if (values.isEmpty()) {
            return Collections.emptySet();
        }

        Set<String> normalized = new LinkedHashSet<>(values.size());

        for (String value : values) {
            LettuceAssert.notNull(value, "Flags and tips must not contain null elements");
            normalized.add(value.toLowerCase(Locale.ROOT));
        }

        return Collections.unmodifiableSet(normalized);
    }

    /**
     * Get the command name.
     *
     * @return the upper-case command name.
     */
    public String getCommand() {
        return command;
    }

    /**
     * Get the subcommand name.
     *
     * @return the upper-case subcommand name, {@code null} if the record is not of a subcommand.
     */
    public String getSubcommand() {
        return subcommand;
    }

    /**
     * Get the command flags.
     *
     * @return the lower-case flags as an unmodifiable set, empty if the command has none.
     */
    public Set<String> getFlags() {
        return flags;
    }

    /**
     * Get the command tips. A tip that carries a value has the form {@code name:value}.
     *
     * @return the lower-case tips as an unmodifiable set, empty if the command has none.
     */
    public Set<String> getTips() {
        return tips;
    }

    /**
     * Check whether the command has a flag.
     *
     * @param flag the lower-case flag, such as {@code readonly}.
     * @return {@code true} if the command has the flag.
     */
    public boolean hasFlags(String flag) {
        return flags.contains(flag);
    }

    /**
     * Check whether the command has a tip, with or without a value.
     *
     * @param tip the lower-case tip name, such as {@code dont_cache} or {@code request_policy}.
     * @return {@code true} if the command has the tip.
     */
    public boolean hasTips(String tip) {
        return tips.contains(tip) || getTip(tip) != null;
    }

    /**
     * Get the value of a tip of the form {@code name:value}.
     *
     * @param tip the lower-case tip name, such as {@code request_policy}.
     * @return the value, such as {@code all_shards}; {@code null} if the command does not have the tip or the tip carries no
     *         value.
     */
    public String getTip(String tip) {

        if (tip == null) {
            return null;
        }

        Optional<String> value = tipValues.get(tip);

        if (value == null) {
            value = Optional.ofNullable(findTipValue(tip));
            tipValues.put(tip, value);
        }

        return value.orElse(null);
    }

    private String findTipValue(String tip) {

        int length = tip.length();

        for (String candidate : tips) {
            if (candidate.length() > length && candidate.charAt(length) == ':' && candidate.startsWith(tip)) {
                return candidate.substring(length + 1);
            }
        }

        return null;
    }

    /**
     * Check whether the command takes at least one key argument.
     *
     * @return {@code true} if the command takes at least one key argument.
     */
    public boolean hasKeyArguments() {
        return keyArguments;
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + " [command=" + command + ", subcommand=" + subcommand + ", flags=" + flags
                + ", tips=" + tips + ", keyArguments=" + keyArguments + "]";
    }

}
