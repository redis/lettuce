/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.test.server.mock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.lettuce.core.cluster.SlotHash;

/**
 * A cluster of {@link MockRedisServer} master nodes that share the slots evenly.
 * <p>
 * Each node answers {@code CLUSTER NODES} and {@code INFO}, which is what the cluster client asks for to load the topology.
 * Commands are not redirected: a node answers whatever it receives. {@link #moveSlots(int, int, int, int)} changes the topology
 * the nodes report.
 */
public class MockRedisCluster implements AutoCloseable {

    private final List<MockRedisServer> nodes = new ArrayList<>();

    // index of the node serving each slot
    private final int[] owners = new int[SlotHash.SLOT_COUNT];

    // number of nodes the cluster started with, which shared the slots
    private final int initialSize;

    private MockRedisCluster(int size) {

        this.initialSize = size;

        for (int i = 0; i < size; i++) {
            nodes.add(MockRedisServer.start());
        }

        // the slot ranges depend on the number of nodes
        for (int i = 0; i < size; i++) {
            Arrays.fill(owners, firstSlot(i), lastSlot(i) + 1, i);
        }

        for (int i = 0; i < size; i++) {
            answerTopologyQueries(i);
        }
    }

    private void answerTopologyQueries(int index) {
        node(index).when("CLUSTER", "NODES").reply(() -> clusterNodes(index));
        node(index).when("INFO").reply(Resp.bulk("# Clients\r\nconnected_clients:1\r\n"));
    }

    /**
     * Start a cluster with the given number of master nodes.
     */
    public static MockRedisCluster start(int size) {
        return new MockRedisCluster(size);
    }

    public synchronized MockRedisServer node(int index) {
        return nodes.get(index);
    }

    /**
     * Add a master node without slots. All nodes report it from now on.
     *
     * @return the index of the new node.
     */
    public synchronized int addNode() {

        nodes.add(MockRedisServer.start());
        int index = nodes.size() - 1;
        answerTopologyQueries(index);
        return index;
    }

    /**
     * Move a range of slots to another node. All nodes report the new topology from now on.
     */
    public synchronized void moveSlots(int firstSlot, int lastSlot, int from, int to) {

        for (int slot = firstSlot; slot <= lastSlot; slot++) {
            if (owners[slot] != from) {
                throw new IllegalArgumentException("Slot " + slot + " is not served by node " + from);
            }
            owners[slot] = to;
        }
    }

    /**
     * @return the {@code CLUSTER NODES} reply of the node for the current topology.
     */
    public synchronized String clusterNodes(int index) {

        StringBuilder text = new StringBuilder();
        for (int i = 0; i < nodes.size(); i++) {
            int port = node(i).getPort();
            text.append(String.format("%040d 127.0.0.1:%d@%d %s - 0 0 %d connected%s\n", i + 1, port, port + 10000,
                    i == index ? "myself,master" : "master", i + 1, slots(i)));
        }
        return Resp.bulk(text.toString());
    }

    /**
     * @return the first slot the node served when the cluster started.
     */
    public int firstSlot(int index) {
        return index * SlotHash.SLOT_COUNT / initialSize;
    }

    /**
     * @return the last slot the node served when the cluster started.
     */
    public int lastSlot(int index) {
        return firstSlot(index + 1) - 1;
    }

    /**
     * @return a key whose slot the node served when the cluster started.
     */
    public String keyFor(int index) {
        return keyIn(firstSlot(index), lastSlot(index));
    }

    /**
     * @return a key whose slot is in the range.
     */
    public String keyIn(int firstSlot, int lastSlot) {

        for (int i = 0;; i++) {
            String key = "key-" + i;
            int slot = SlotHash.getSlot(key);
            if (slot >= firstSlot && slot <= lastSlot) {
                return key;
            }
        }
    }

    @Override
    public synchronized void close() {
        nodes.forEach(MockRedisServer::close);
    }

    /**
     * @return the slot ranges served by the node, each with a leading space.
     */
    private String slots(int index) {

        StringBuilder ranges = new StringBuilder();
        for (int slot = 0; slot < owners.length; slot++) {
            if (owners[slot] != index) {
                continue;
            }
            int first = slot;
            while (slot + 1 < owners.length && owners[slot + 1] == index) {
                slot++;
            }
            ranges.append(' ').append(first).append('-').append(slot);
        }
        return ranges.toString();
    }

}
