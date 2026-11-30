/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Notable moments of the run, printed at the top of the report.
 */
final class Timeline {

    private final Clock clock;

    private final List<String> entries = new CopyOnWriteArrayList<>();

    Timeline(Clock clock) {
        this.clock = clock;
    }

    void add(String entry) {
        entries.add(clock.elapsed() + "  " + entry);
    }

    List<String> entries() {
        return entries;
    }

}
