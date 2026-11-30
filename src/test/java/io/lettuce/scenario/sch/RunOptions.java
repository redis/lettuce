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

    // cluster connections of the synchronous workload, per client
    final int connectionCount = Integer.getInteger("connections", 4);

    // keys of the closed-loop workloads
    final int keyCount = Integer.getInteger("keys", 2000);

    // pause between two iterations of the closed-loop workloads
    final long pauseMillis = Long.getLong("pauseMillis", 2);

    final Duration timeout = Duration.ofMillis(Long.getLong("timeoutMillis", 500));

    final Duration relaxed = Duration.ofMillis(Long.getLong("relaxedMillis", 10000));

    // how long the BLPOP of the blocking probe blocks on the server
    final long blockSeconds = Long.getLong("blockSeconds", 2);

    // commands per second sent to each shard by the fixed-rate workload
    final int ratePerShard = Integer.getInteger("rate", 50);

    final boolean syncWorkload = Boolean.getBoolean("sync");

    final boolean spreadWorkload = "spread".equals(System.getProperty("workload"));

}
