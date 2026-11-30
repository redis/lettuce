/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

/**
 * Time since the start of the run.
 */
final class Clock {

    final long startedAt = System.nanoTime();

    double seconds() {
        return (System.nanoTime() - startedAt) / 1_000_000_000.0;
    }

    String elapsed() {
        return String.format("%8.3f", seconds());
    }

}
