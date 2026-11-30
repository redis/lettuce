/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import io.lettuce.core.RedisURI;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;

/**
 * Observes the server independent of the clients under test: a {@link DirectProbe} per master that exists at start and one
 * {@link ControlProbe} on the database endpoint.
 */
final class EnvironmentProbes {

    private final RunContext run;

    final List<DirectProbe> directProbes = new CopyOnWriteArrayList<>();

    private ControlProbe controlProbe;

    EnvironmentProbes(RunContext run) {
        this.run = run;
    }

    void start(RedisURI uri, Iterable<RedisClusterNode> topology) {

        for (RedisClusterNode node : topology) {
            if (node.is(RedisClusterNode.NodeFlag.UPSTREAM) && !node.getSlots().isEmpty()) {
                directProbes.add(new DirectProbe(run, uri, node));
            }
        }
        controlProbe = new ControlProbe(run, uri);
    }

    /**
     * @param moment the notification that was just received
     */
    void timeRefreshSteps(String moment) {
        directProbes.forEach(probe -> probe.timeRefreshSteps(moment));
    }

    void close() throws Exception {

        for (DirectProbe probe : directProbes) {
            probe.close();
        }
        if (controlProbe != null) {
            controlProbe.close();
        }
    }

}
