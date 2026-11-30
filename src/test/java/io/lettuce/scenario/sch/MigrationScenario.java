/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

/**
 * How the migration is triggered and what is restored afterwards.
 */
interface MigrationScenario {

    void trigger() throws Exception;

    void cleanup() throws Exception;

    String bdbId();

}
