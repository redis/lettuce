/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

import io.lettuce.core.protocol.ProtocolKeyword;

/**
 * Looks up the {@link CommandMetadata} record of a command.
 * <p>
 * An implementation is called for every dispatched command and from several threads, so it must be thread-safe and fast. It
 * should return the same record instance for the same command as long as the metadata of that command does not change:
 * {@link EligibilityAlgorithm#builtin()} keeps its verdict per record instance.
 *
 * @since 8.0
 */
@FunctionalInterface
public interface CommandMetadataSource {

    /**
     * Resolve the record of a command.
     *
     * @param command the command type, must not be {@code null}.
     * @param subcommand the first argument of the call if it is a keyword, {@code null} otherwise. It is not necessarily a
     *        subcommand of {@code command}.
     * @return the record, or {@code null} if the command is unknown to this source.
     */
    CommandMetadata resolve(ProtocolKeyword command, ProtocolKeyword subcommand);

    /**
     * Return the default source. It holds the records of the commands of one Redis server version, taken from the
     * {@code COMMAND} reply of that server. It resolves the record of {@code command} and {@code subcommand} together first,
     * then the record of {@code command} alone.
     *
     * @return the built-in source.
     */
    static CommandMetadataSource builtin() {
        return BuiltinCommandMetadataSource.INSTANCE;
    }

}
