/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.out;

import io.lettuce.scenario.RedisEnterpriseConfig;

/**
 * Migrates the first master shard of an existing database to another node with {@code rladmin migrate shard}.
 */
final class ShardMigration implements MigrationScenario {

    private final RunContext run;

    private final String bdbId;

    private String shardId;

    private String sourceNode;

    ShardMigration(RunContext run, String bdbId) {
        this.run = run;
        this.bdbId = bdbId;
    }

    @Override
    public void trigger() {

        RedisEnterpriseConfig config = RedisEnterpriseConfig.discover(FaultInjector.client(), bdbId);
        shardId = config.getFirstMasterShardId();
        sourceNode = config.getNodeWithMasterShards();
        String targetNode = config.getEmptyNode();

        if (targetNode == null || targetNode.equals(sourceNode)) {
            targetNode = null;
            for (String nodeId : config.getNodeIds()) {
                String numeric = nodeId.contains(":") ? nodeId.split(":")[1] : nodeId;
                if (!numeric.equals(sourceNode)) {
                    targetNode = numeric;
                    break;
                }
            }
        }

        if (targetNode == null) {
            throw new IllegalStateException("No target node for shard " + shardId + " on node " + sourceNode);
        }

        String command = "migrate shard " + shardId + " target_node " + targetNode;

        run.timeline.add("rladmin " + command + " (from node " + sourceNode + ") sent");
        out.println("Migrating: rladmin " + command + " (from node " + sourceNode + ")");
        FaultInjector.rladmin(bdbId, command);
        run.timeline.add("rladmin " + command + " completed");
    }

    @Override
    public String bdbId() {
        return bdbId;
    }

    @Override
    public void cleanup() {

        if (shardId != null && Boolean.parseBoolean(System.getProperty("restore", "true"))) {
            out.println("Restoring: migrating shard " + shardId + " back to node " + sourceNode);
            FaultInjector.rladmin(bdbId, "migrate shard " + shardId + " target_node " + sourceNode);
        }
    }

}
