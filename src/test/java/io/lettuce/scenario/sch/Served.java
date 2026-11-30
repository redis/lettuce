/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import java.util.concurrent.atomic.LongAdder;

/**
 * What one node did for one shard, as seen by the latency recorder of one client.
 */
final class Served {

    final LongAdder commands = new LongAdder();

    final LongAdder afterSmigrated = new LongAdder();

    // seconds since start when the first and the last command were sent
    double firstSentAt = -1;

    double lastSentAt = -1;

    synchronized void sent(double at) {
        if (firstSentAt < 0 || at < firstSentAt) {
            firstSentAt = at;
        }
        if (at > lastSentAt) {
            lastSentAt = at;
        }
    }

    synchronized double firstSentAt() {
        return firstSentAt;
    }

    synchronized double lastSentAt() {
        return lastSentAt;
    }

}
