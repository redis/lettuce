/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.JSON;
import static io.lettuce.scenario.sch.Support.describe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.cluster.SlotHash;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;

/**
 * Fixture of the fixed-rate workload: the master shards as they are at start, each with three fixed keys named
 * {@code smig:load:<n>} that hash to the first, a middle and the last slot of the shard. All clients send to the same keys.
 */
final class LoadFixture {

    private final Trace trace;

    // master shards at start, ordered by first slot
    final List<Shard> shards = new CopyOnWriteArrayList<>();

    final Map<String, Shard> shardByKey = new ConcurrentHashMap<>();

    LoadFixture(Trace trace) {
        this.trace = trace;
    }

    /**
     * Records the master shards of the topology once, with three keys each: in the first, a middle and the last slot.
     */
    synchronized void init(Iterable<RedisClusterNode> topology) {

        if (!shards.isEmpty()) {
            return;
        }

        List<RedisClusterNode> masters = new ArrayList<>();
        for (RedisClusterNode node : topology) {
            if (node.is(RedisClusterNode.NodeFlag.UPSTREAM) && !node.getSlots().isEmpty()) {
                masters.add(node);
            }
        }
        masters.sort((a, b) -> Integer.compare(a.getSlots().get(0), b.getSlots().get(0)));

        ArrayNode traced = JSON.createArrayNode();

        for (RedisClusterNode node : masters) {

            List<Integer> slots = node.getSlots();
            int first = slots.get(0);
            int last = slots.get(slots.size() - 1);
            String[] keys = { loadKeyForSlot(first), loadKeyForSlot(slots.get(slots.size() / 2)), loadKeyForSlot(last) };
            Shard shard = new Shard(shards.size(), describe(node), first, last, keys);

            for (String key : keys) {
                shardByKey.put(key, shard);
            }
            shards.add(shard);

            ObjectNode entry = traced.addObject().put("shard", shard.index).put("node", shard.node).put("slots", shard.slots());
            ArrayNode tracedKeys = entry.putArray("keys");
            for (String key : keys) {
                tracedKeys.add(key);
            }
        }

        trace.emit(trace.event("shards").set("shards", traced));
    }

    private static String loadKeyForSlot(int slot) {

        for (int i = 0;; i++) {
            String key = "smig:load:" + i;
            if (SlotHash.getSlot(key) == slot) {
                return key;
            }
        }
    }

}
