/*
 * Copyright 2026-Present, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 *
 * This file contains contributions from third-party contributors
 * licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.lettuce.core.masterreplica;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import io.lettuce.core.RedisURI;
import io.lettuce.core.event.jfr.EventRecorder;
import io.lettuce.core.models.role.RedisNodeDescription;
import io.netty.util.concurrent.EventExecutorGroup;
import io.netty.util.concurrent.ScheduledFuture;
import io.netty.util.internal.logging.InternalLogger;
import io.netty.util.internal.logging.InternalLoggerFactory;

/**
 * Scheduler utility to refresh a Sentinel-managed Master/Replica topology and to retry a refresh that did not return any nodes.
 * <p>
 * A refresh that returns an empty node list updates the known nodes with an empty list because none of the nodes returned by
 * Sentinel could be reached. Without a retry, the connection would remain without known nodes until Sentinel publishes another
 * topology event. This scheduler retries such a refresh after a delay and stops retrying once a refresh returns nodes or the
 * connection is closed.
 */
class SentinelTopologyRefreshScheduler implements Runnable {

    private static final InternalLogger LOG = InternalLoggerFactory.getInstance(SentinelTopologyRefreshScheduler.class);

    /**
     * Delay before retrying a topology refresh that returned no nodes. The delay matches the rate limit applied to Sentinel
     * topology events.
     */
    static final Duration RETRY_DELAY = Duration.ofSeconds(5);

    private final MasterReplicaTopologyRefresh refresh;

    private final MasterReplicaConnectionProvider<?, ?> connectionProvider;

    private final RedisURI redisURI;

    private final EventExecutorGroup eventExecutorGroup;

    // The scheduler monitor guards the current refresh, the queued event and the retry timer.
    private boolean refreshInProgress;

    private boolean refreshPending;

    private Retry retry;

    private volatile boolean closed;

    SentinelTopologyRefreshScheduler(MasterReplicaTopologyRefresh refresh,
            MasterReplicaConnectionProvider<?, ?> connectionProvider, RedisURI redisURI,
            EventExecutorGroup eventExecutorGroup) {
        this.refresh = refresh;
        this.connectionProvider = connectionProvider;
        this.redisURI = redisURI;
        this.eventExecutorGroup = eventExecutorGroup;
    }

    @Override
    public void run() {

        synchronized (this) {
            if (closed) {
                return;
            }
            if (refreshInProgress) {
                // Sentinel may have promoted a replica since the current refresh queried the node roles.
                refreshPending = true;
                return;
            }
            refreshInProgress = true;
        }

        refresh();
    }

    private void refresh() {

        if (closed) {
            return;
        }

        try {
            LOG.debug("Refreshing topology");
            refresh.getNodesAsync(redisURI).whenComplete(this::onRefreshComplete);
        } catch (Exception e) {
            onRefreshComplete(null, e);
        }
    }

    private void onRefreshComplete(List<RedisNodeDescription> nodes, Throwable error) {

        if (closed) {
            return;
        }

        boolean retryNeeded = true;
        try {
            if (error != null) {
                LOG.error("Error during background refresh", error);
            } else {
                applyTopology(nodes);
                retryNeeded = nodes.isEmpty();
            }
        } catch (Exception e) {
            LOG.error("Error during background refresh", e);
        }

        synchronized (this) {
            if (closed) {
                return;
            }
            if (!retryNeeded) {
                cancelRetry();
            }
            if (!refreshPending) {
                refreshInProgress = false;
                if (retryNeeded) {
                    scheduleRetry();
                }
                return;
            }
            refreshPending = false;
        }

        // Keep ownership of the refresh while handing off to the coalesced Sentinel event.
        refresh();
    }

    private void applyTopology(List<RedisNodeDescription> nodes) {

        EventRecorder.getInstance().record(new MasterReplicaTopologyChangedEvent(redisURI, nodes));

        if (nodes.isEmpty()) {
            LOG.warn("Topology refresh returned no nodes from {}", redisURI);
        }

        LOG.debug("New topology: {}", nodes);
        connectionProvider.setKnownNodes(nodes);
    }

    private void scheduleRetry() {

        if (retry != null || eventExecutorGroup.isShuttingDown()) {
            return;
        }

        try {
            Retry task = new Retry();
            task.future = eventExecutorGroup.schedule(task, RETRY_DELAY.toMillis(), TimeUnit.MILLISECONDS);
            retry = task;
        } catch (RejectedExecutionException e) {
            LOG.debug("Cannot schedule topology refresh retry", e);
        }
    }

    private void cancelRetry() {

        if (retry != null) {
            retry.future.cancel(false);
            retry = null;
        }
    }

    synchronized void close() {
        closed = true;
        refreshPending = false;
        cancelRetry();
    }

    private class Retry implements Runnable {

        private ScheduledFuture<?> future;

        @Override
        public void run() {

            synchronized (SentinelTopologyRefreshScheduler.this) {
                // A cancelled task may already be running while a newer retry is pending.
                if (retry != this) {
                    return;
                }
                retry = null;
                if (refreshInProgress) {
                    // The running refresh will rearm the timer if it still finds no nodes.
                    return;
                }
                refreshInProgress = true;
            }

            refresh();
        }

    }

}
