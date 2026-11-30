/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

/**
 * Result of one workload command.
 */
enum Outcome {

    OK, TIMEOUT, REDIRECT_EXHAUSTED, COMMAND_ERROR, CONNECTION_ERROR

}
