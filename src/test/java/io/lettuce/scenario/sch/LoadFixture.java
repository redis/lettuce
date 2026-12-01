/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.JSON;
import static io.lettuce.scenario.sch.Support.describe;
import static io.lettuce.scenario.sch.Support.slotBounds;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.cluster.SlotHash;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;

/**
 * Fixture of the fixed-rate workload: the master shards as they are at start, each with three fixed keys named
 * {@code smig:load:<n>} that hash to the first, a middle and the last slot of the shard. All clients send to the same keys.
 * <p>
 * The shards are those of the database when the fault injector reports them, so shards that share a node each get their keys.
 * Otherwise they are the masters of the client's topology, which shows one slot range per node.
 */
final class LoadFixture {

    private final Trace trace;

    // master shards at start, ordered by first slot
    final List<Shard> shards = new CopyOnWriteArrayList<>();

    final Map<String, Shard> shardByKey = new ConcurrentHashMap<>();

    // first and last slot of every range, per master shard of the database; empty if not known
    private final List<int[]> databaseShards = new ArrayList<>();

    LoadFixture(Trace trace) {
        this.trace = trace;
    }

    /**
     * @param databaseShards the shards of the database as the fault injector reports them: {@code role} and {@code slots}
     */
    synchronized void useDatabaseShards(JsonNode databaseShards) {

        for (JsonNode shard : databaseShards) {
            int[] bounds = slotBounds(shard.path("slots").asText());
            if ("master".equals(shard.path("role").asText()) && bounds.length > 0) {
                this.databaseShards.add(bounds);
            }
        }
    }

    /**
     * Records the master shards once, with three keys each: in the first, a middle and the last slot.
     */
    synchronized void init(Iterable<RedisClusterNode> topology) {

        if (!shards.isEmpty()) {
            return;
        }

        // slots of every shard, with the node that serves them
        Map<List<Integer>, String> slotsByShard = new LinkedHashMap<>();

        for (int[] bounds : databaseShards) {
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i + 1 < bounds.length; i += 2) {
                for (int slot = bounds[i]; slot <= bounds[i + 1]; slot++) {
                    slots.add(slot);
                }
            }
            slotsByShard.put(slots, owner(topology, slots.get(0)));
        }

        if (slotsByShard.isEmpty()) {
            for (RedisClusterNode node : topology) {
                if (node.is(RedisClusterNode.NodeFlag.UPSTREAM) && !node.getSlots().isEmpty()) {
                    slotsByShard.put(node.getSlots(), describe(node));
                }
            }
        }

        List<List<Integer>> ordered = new ArrayList<>(slotsByShard.keySet());
        ordered.sort((a, b) -> Integer.compare(a.get(0), b.get(0)));

        ArrayNode traced = JSON.createArrayNode();

        for (List<Integer> slots : ordered) {

            int first = slots.get(0);
            int last = slots.get(slots.size() - 1);
            String[] keys = { loadKeyForSlot(first), loadKeyForSlot(slots.get(slots.size() / 2)), loadKeyForSlot(last) };
            Shard shard = new Shard(shards.size(), slotsByShard.get(slots), first, last, keys);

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

    private static String owner(Iterable<RedisClusterNode> topology, int slot) {

        for (RedisClusterNode node : topology) {
            if (node.is(RedisClusterNode.NodeFlag.UPSTREAM) && node.hasSlot(slot)) {
                return describe(node);
            }
        }
        return "unknown";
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
