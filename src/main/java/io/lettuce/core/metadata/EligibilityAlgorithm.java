/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

/**
 * Decides whether the reply of a command call may be cached at all.
 * <p>
 * An implementation is called for every dispatched command and from several threads, so it must be thread-safe and fast.
 *
 * @since 8.0
 */
@FunctionalInterface
public interface EligibilityAlgorithm {

    /**
     * Decide whether the reply of a call may be cached.
     *
     * @param metadata the record of the command, {@code null} if the {@link CommandMetadataSource} does not know the command.
     * @param invocation the call, must not be {@code null}.
     * @return {@code true} if the reply may be cached.
     */
    boolean isEligible(CommandMetadata metadata, CommandInvocation invocation);

    /**
     * Return the default algorithm. A command is eligible if its record has the {@code readonly} flag, takes at least one key
     * argument, and has none of the {@code blocking} and {@code script_runner} flags and none of the {@code dont_cache} and
     * {@code nondeterministic_output} tips. A command without a record is not eligible. The verdict depends on the record only,
     * and is kept per record instance.
     *
     * @return the built-in algorithm.
     */
    static EligibilityAlgorithm builtin() {
        return BuiltinEligibility.INSTANCE;
    }

}
