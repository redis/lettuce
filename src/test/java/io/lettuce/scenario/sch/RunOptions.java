/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import java.time.Duration;

/**
 * Settings of one run, read from system properties.
 */
final class RunOptions {

    final Duration timeout = Duration.ofMillis(Long.getLong("timeoutMillis", 500));

    final Duration relaxed = Duration.ofMillis(Long.getLong("relaxedMillis", 10000));

    // how long the BLPOP of the blocking probe blocks on the server
    final long blockSeconds = Long.getLong("blockSeconds", 2);

    // commands per second sent to each shard by the fixed-rate workload
    final int ratePerShard = Integer.getInteger("rate", 50);

}
