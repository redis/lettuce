/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The default {@link EligibilityAlgorithm}. It decides on the {@link CommandMetadata} record only and keeps the verdict per
 * record instance, so a record is evaluated once.
 */
enum BuiltinEligibility implements EligibilityAlgorithm {

    INSTANCE;

    // CommandMetadata has identity equality: one verdict per record instance.
    private final Map<CommandMetadata, Boolean> verdicts = new ConcurrentHashMap<>();

    @Override
    public boolean isEligible(CommandMetadata metadata, CommandInvocation invocation) {

        if (metadata == null) {
            return false;
        }

        Boolean verdict = verdicts.get(metadata);

        if (verdict == null) {
            verdict = isClientSideCacheable(metadata);
            verdicts.put(metadata, verdict);
        }

        return verdict;
    }

    private static boolean isClientSideCacheable(CommandMetadata metadata) {

        if (metadata.hasTips("dont_cache")) {
            return false;
        }

        if (!metadata.hasFlags("readonly")) {
            return false;
        }

        if (metadata.hasFlags("blocking")) {
            return false;
        }

        if (!metadata.hasKeyArguments()) {
            return false;
        }

        if (metadata.hasTips("nondeterministic_output")) {
            return false;
        }

        return !metadata.hasFlags("script_runner");
    }

}
