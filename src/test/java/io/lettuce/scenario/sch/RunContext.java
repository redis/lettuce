/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * What the parts of one run share: its settings, clock, trace, the state of the migration and the load fixture.
 */
final class RunContext {

    final RunOptions options = new RunOptions();

    final Clock clock = new Clock();

    final Trace trace = new Trace(clock);

    final Timeline timeline = new Timeline(clock);

    final MigrationState migration = new MigrationState(trace, timeline);

    final LoadFixture fixture = new LoadFixture(trace);

    final EnvironmentProbes environment = new EnvironmentProbes(this);

    // cleared to stop the workloads and probes
    final AtomicBoolean running = new AtomicBoolean(true);

    // seconds since start when the load was stopped, or -1
    volatile double loadStoppedAt = -1;

}
