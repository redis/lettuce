/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

/**
 * A master shard as it was at start, with the keys the fixed-rate workload sends to it.
 */
final class Shard {

    final int index;

    final String node;

    final int firstSlot;

    final int lastSlot;

    final String[] keys;

    Shard(int index, String node, int firstSlot, int lastSlot, String[] keys) {
        this.index = index;
        this.node = node;
        this.firstSlot = firstSlot;
        this.lastSlot = lastSlot;
        this.keys = keys;
    }

    String slots() {
        return firstSlot + "-" + lastSlot;
    }

    boolean moved(boolean[] movedSlots) {
        return movedSlots != null && movedSlots[firstSlot];
    }

}
