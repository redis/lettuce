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
import java.util.concurrent.CompletionStage;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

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

    private final AtomicBoolean refreshInProgress = new AtomicBoolean();

    /**
     * Guards scheduling and cancellation of the retry task so that at most one retry is pending and closing cannot race with
     * scheduling a retry.
     */
    private final Object retryLock = new Object();

    private ScheduledFuture<?> retryFuture;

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
        refresh();
    }

    /**
     * Refresh the topology. Concurrent invocations are ignored while a refresh is in progress.
     */
    void refresh() {

        if (closed || !refreshInProgress.compareAndSet(false, true)) {
            return;
        }

        try {
            LOG.debug("Refreshing topology");
            CompletionStage<List<RedisNodeDescription>> refreshStage = refresh.getNodesAsync(redisURI);
            refreshStage.whenComplete((nodes, throwable) -> {

                try {

                    if (closed) {
                        return;
                    }

                    if (throwable != null) {
                        LOG.error("Error during background refresh", throwable);
                        scheduleRetry();
                        return;
                    }

                    try {
                        applyTopology(nodes);
                    } catch (Exception e) {
                        LOG.error("Error during background refresh", e);
                        scheduleRetry();
                    }
                } finally {
                    refreshInProgress.set(false);
                }
            });
        } catch (Exception e) {
            refreshInProgress.set(false);
            LOG.error("Error during background refresh", e);
            scheduleRetry();
        }
    }

    private void applyTopology(List<RedisNodeDescription> nodes) {

        if (closed) {
            return;
        }

        EventRecorder.getInstance().record(new MasterReplicaTopologyChangedEvent(redisURI, nodes));

        if (nodes.isEmpty()) {
            LOG.warn("Topology refresh returned no nodes from {}", redisURI);
        }

        LOG.debug("New topology: {}", nodes);
        connectionProvider.setKnownNodes(nodes);

        if (nodes.isEmpty()) {
            scheduleRetry();
        } else {
            cancelRetry();
        }
    }

    private void scheduleRetry() {

        synchronized (retryLock) {

            if (closed || retryFuture != null) {
                return;
            }

            if (eventExecutorGroup.isShuttingDown()) {
                LOG.debug("Cannot schedule topology refresh retry because the event executor is shutting down");
                return;
            }

            try {
                retryFuture = eventExecutorGroup.schedule(this::runRetry, RETRY_DELAY.toMillis(), TimeUnit.MILLISECONDS);
                LOG.debug("Scheduled topology refresh retry in {} ms", RETRY_DELAY.toMillis());
            } catch (RejectedExecutionException e) {
                LOG.debug("Cannot schedule topology refresh retry", e);
            }
        }
    }

    private void runRetry() {

        boolean retry;

        synchronized (retryLock) {
            retryFuture = null;
            retry = !closed;
        }

        if (retry) {
            LOG.debug("Retrying topology refresh");
            refresh();
        }
    }

    private void cancelRetry() {

        ScheduledFuture<?> future;

        synchronized (retryLock) {
            future = retryFuture;
            retryFuture = null;
        }

        if (future != null) {
            future.cancel(false);
        }
    }

    /**
     * Cancel a pending retry and prevent further refreshes.
     */
    void close() {

        ScheduledFuture<?> future;

        synchronized (retryLock) {
            closed = true;
            future = retryFuture;
            retryFuture = null;
        }

        if (future != null) {
            future.cancel(false);
        }
    }

}
