/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.test.server.mock;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link MockRedisCluster}.
 */
@Tag(UNIT_TEST)
class MockRedisClusterUnitTests {

    @Test
    void shouldReportTheSlotRangesOfEachNode() {

        try (MockRedisCluster cluster = MockRedisCluster.start(3)) {

            String topology = cluster.clusterNodes(0);

            for (int node = 0; node < 3; node++) {
                assertThat(topology).contains(" connected " + cluster.firstSlot(node) + "-" + cluster.lastSlot(node) + "\n");
            }
            assertThat(cluster.firstSlot(0)).isZero();
            assertThat(cluster.firstSlot(1)).isEqualTo(5461);
            assertThat(cluster.firstSlot(2)).isEqualTo(10922);
            assertThat(cluster.lastSlot(2)).isEqualTo(16383);
        }
    }

    @Test
    void shouldMoveTheSlotsOfANode() {

        try (MockRedisCluster cluster = MockRedisCluster.start(3)) {

            cluster.moveSlots(cluster.firstSlot(1), cluster.lastSlot(1), 1, 2);

            assertThat(cluster.clusterNodes(0)).contains(" connected 0-5460\n").contains(" connected 5461-16383\n");
        }
    }

}
