/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.abbreviate;

import java.util.Collections;
import java.util.concurrent.CompletionStage;

import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.RedisURI;
import io.lettuce.core.cluster.RedisClusterClient;
import io.lettuce.core.cluster.topology.ClusterTopologyRefresh;
import io.lettuce.core.resource.ClientResources;

/**
 * Reports when a topology refresh of this client starts and ends. Lettuce publishes no event for that, so this is the one
 * observation that does not use public API: it overrides the protected {@code createTopologyRefresh()}.
 */
final class TracedClusterClient extends RedisClusterClient {

    private final RunContext run;

    private final String name;

    private final Runnable onRefresh;

    /**
     * @param onRefresh called for every refresh started after {@code SMIGRATED}
     */
    TracedClusterClient(RunContext run, ClientResources resources, RedisURI uri, String name, Runnable onRefresh) {
        super(resources, Collections.singleton(uri));
        this.run = run;
        this.name = name;
        this.onRefresh = onRefresh;
    }

    @Override
    protected ClusterTopologyRefresh createTopologyRefresh() {

        ClusterTopologyRefresh delegate = super.createTopologyRefresh();

        return (seeds, connectTimeout, discovery) -> {

            if (discovery) {
                return delegate.loadViews(seeds, connectTimeout, true);
            }

            // only the refresh from the destinations of a migration loads without discovery
            run.trace.emit(run.trace.event("client").put("client", name).put("name", "seeded-refresh").put("detail",
                    String.valueOf(seeds)));
            return traced(delegate.loadViews(seeds, connectTimeout, false), System.nanoTime(), "seeds");
        };
    }

    @Override
    public CompletionStage<Void> refreshPartitionsAsync() {
        return traced(super.refreshPartitionsAsync(), System.nanoTime(), "regular");
    }

    private <T> CompletionStage<T> traced(CompletionStage<T> refresh, long started, String sources) {

        if (run.migration.smigratedAt >= 0) {
            onRefresh.run();
        }

        run.trace.emit(run.trace.event("refresh").put("client", name).put("name", "started").put("sources", sources));

        return refresh.whenComplete((ignore, error) -> {
            ObjectNode node = run.trace.event("refresh").put("client", name).put("name", error == null ? "completed" : "failed")
                    .put("ms", (System.nanoTime() - started) / 1_000_000);
            if (error != null) {
                node.put("detail", abbreviate(String.valueOf(error.getMessage()), 160));
            }
            run.trace.emit(node);
        });
    }

}
