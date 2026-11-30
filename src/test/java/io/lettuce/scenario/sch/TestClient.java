/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.startThread;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import io.lettuce.core.MaintNotificationsConfig;
import io.lettuce.core.RedisURI;
import io.lettuce.core.Subscription;
import io.lettuce.core.TimeoutOptions;
import io.lettuce.core.cluster.ClusterClientOptions;
import io.lettuce.core.cluster.ClusterTopologyRefreshOptions;
import io.lettuce.core.cluster.RedisClusterClient;
import io.lettuce.core.cluster.api.StatefulRedisClusterConnection;
import io.lettuce.core.protocol.ProtocolVersion;
import io.lettuce.core.resource.ClientResources;

/**
 * One cluster client under test with its connections: the client options that make it {@code SCH-ON}, {@code SCH-ON-ADAPT} or
 * {@code SCH-OFF-ADAPT}, its {@link Workload}, its {@link ClientObserver} and its {@link ClientResults}.
 */
final class TestClient {

    private final RunContext run;

    final String name;

    // maintenance notifications enabled
    final boolean maintenance;

    // all adaptive refresh triggers enabled
    final boolean adaptive;

    final ClientResults results;

    private final ClientObserver observer;

    private final Workload workload;

    private final List<StatefulRedisClusterConnection<String, String>> connections = new ArrayList<>();

    private final List<Thread> threads = new ArrayList<>();

    RedisClusterClient client;

    private ClientResources resources;

    private Subscription eventSubscription;

    TestClient(RunContext run, String name, boolean maintenance, boolean adaptive) {
        this.run = run;
        this.name = name;
        this.maintenance = maintenance;
        this.adaptive = adaptive;
        this.results = new ClientResults(run, name);
        this.observer = new ClientObserver(run, name, maintenance && !adaptive, results);
        this.workload = new Workload(run, name, results);
    }

    /**
     * Connects the client and starts its workload and observers.
     */
    void start(RedisURI uri) {

        RunOptions options = run.options;

        ClusterTopologyRefreshOptions.Builder refresh = ClusterTopologyRefreshOptions.builder().enablePeriodicRefresh(false);
        if (adaptive) {
            refresh.enableAllAdaptiveRefreshTriggers();
        } else {
            refresh.disableAllAdaptiveRefreshTriggers();
        }

        ClusterClientOptions.Builder builder = ClusterClientOptions.builder();
        builder.topologyRefreshOptions(refresh.build());
        builder.protocolVersion(ProtocolVersion.RESP3);
        builder.maintNotificationsConfig(
                maintenance ? MaintNotificationsConfig.enabled() : MaintNotificationsConfig.disabled());
        builder.timeoutOptions(TimeoutOptions.builder().fixedTimeout(options.timeout)
                .relaxedTimeoutsDuringMaintenance(options.relaxed).build());

        resources = ClientResources.builder().commandLatencyRecorder(observer.servedByRecorder()).build();
        client = new TracedClusterClient(run, resources, uri, name, results.refreshes::increment);
        client.setOptions(builder.build());
        eventSubscription = client.getResources().eventBus().subscribe(observer::onEvent);

        StatefulRedisClusterConnection<String, String> probeConnection = connect("blocking-probe");

        run.fixture.init(client.getPartitions());
        results.initShards();

        if (options.syncWorkload) {
            for (int i = 0; i < options.connectionCount; i++) {
                StatefulRedisClusterConnection<String, String> connection = connect("sync-" + i);
                threads.add(startThread(name + "-workload-" + i, () -> workload.closedLoopSync(connection)));
            }
        }

        threads.add(startThread(name + "-blocking-probe", () -> workload.blockingProbe(probeConnection)));

        StatefulRedisClusterConnection<String, String> asyncConnection = connect("async");
        threads.add(
                startThread(name + "-async-workload", options.spreadWorkload ? () -> workload.closedLoopAsync(asyncConnection)
                        : () -> workload.fixedRate(asyncConnection)));
        threads.add(startThread(name + "-routing-watch", () -> observer.watchRouting(client)));
    }

    /**
     * @param label names the cluster connection in the trace
     */
    private StatefulRedisClusterConnection<String, String> connect(String label) {

        StatefulRedisClusterConnection<String, String> connection = client.connect();
        connection.addListener((node, message) -> observer.onPush(label, node, message));
        connections.add(connection);
        return connection;
    }

    void join() throws InterruptedException {

        for (Thread thread : threads) {
            thread.join(TimeUnit.SECONDS.toMillis(run.options.blockSeconds + 5));
        }
    }

    void close() throws Exception {

        if (client == null) {
            return;
        }

        if (eventSubscription != null) {
            eventSubscription.close();
        }
        for (StatefulRedisClusterConnection<String, String> connection : connections) {
            connection.closeAsync();
        }
        client.shutdownAsync(0, 2, TimeUnit.SECONDS).get(10, TimeUnit.SECONDS);
        resources.shutdown(0, 2, TimeUnit.SECONDS).get(10, TimeUnit.SECONDS);
    }

}
