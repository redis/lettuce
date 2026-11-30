/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

/**
 * Phase of the run, as observed by {@code SCH-ON}: {@code BEFORE} the first {@code SMIGRATING}, {@code MIGRATING} until
 * {@code SMIGRATED}, {@code REFRESHING} until its topology changes, {@code AFTER} from then on.
 */
enum Phase {

    BEFORE, MIGRATING, REFRESHING, AFTER

}
