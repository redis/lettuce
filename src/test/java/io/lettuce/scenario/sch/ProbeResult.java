/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

/**
 * Result of one {@code BLPOP} of the blocking probe: {@code COMPLETED} means the timeouts were relaxed, {@code TIMED_OUT} that
 * they were normal.
 */
enum ProbeResult {

    COMPLETED, TIMED_OUT, FAILED

}
