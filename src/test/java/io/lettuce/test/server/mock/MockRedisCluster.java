/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.test.server.mock;

import java.util.ArrayList;
import java.util.List;

import io.lettuce.core.cluster.SlotHash;

/**
 * A cluster of {@link MockRedisServer} master nodes that share the slots evenly.
 * <p>
 * Each node answers {@code CLUSTER NODES} and {@code INFO}, which is what the cluster client asks for to load the topology.
 * Commands are not redirected: a node answers whatever it receives.
 */
public class MockRedisCluster implements AutoCloseable {

    private final List<MockRedisServer> nodes = new ArrayList<>();

    private MockRedisCluster(int size) {

        for (int i = 0; i < size; i++) {
            nodes.add(MockRedisServer.start());
        }

        for (int i = 0; i < size; i++) {
            String clusterNodes = Resp.bulk(clusterNodes(i));
            node(i).when("CLUSTER").reply(clusterNodes);
            node(i).when("INFO").reply(Resp.bulk("# Clients\r\nconnected_clients:1\r\n"));
        }
    }

    /**
     * Start a cluster with the given number of master nodes.
     */
    public static MockRedisCluster start(int size) {
        return new MockRedisCluster(size);
    }

    public MockRedisServer node(int index) {
        return nodes.get(index);
    }

    /**
     * @return the first slot served by the node.
     */
    public int firstSlot(int index) {
        return index * SlotHash.SLOT_COUNT / nodes.size();
    }

    /**
     * @return the last slot served by the node.
     */
    public int lastSlot(int index) {
        return firstSlot(index + 1) - 1;
    }

    /**
     * @return a key whose slot is served by the node.
     */
    public String keyFor(int index) {

        for (int i = 0;; i++) {
            String key = "key-" + i;
            int slot = SlotHash.getSlot(key);
            if (slot >= firstSlot(index) && slot <= lastSlot(index)) {
                return key;
            }
        }
    }

    @Override
    public void close() {
        nodes.forEach(MockRedisServer::close);
    }

    private String clusterNodes(int self) {

        StringBuilder text = new StringBuilder();
        for (int i = 0; i < nodes.size(); i++) {
            int port = node(i).getPort();
            text.append(String.format("%040d 127.0.0.1:%d@%d %s - 0 0 %d connected %d-%d\n", i + 1, port, port + 10000,
                    i == self ? "myself,master" : "master", i + 1, firstSlot(i), lastSlot(i)));
        }
        return text.toString();
    }

}
