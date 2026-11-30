/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.JSON;
import static io.lettuce.scenario.sch.Support.out;

import java.io.File;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import io.lettuce.core.RedisURI;
import io.lettuce.test.env.Endpoints;
import io.lettuce.test.env.Endpoints.Endpoint;

/**
 * The database under test and how its migration is triggered, chosen from the arguments and system properties:
 * <ul>
 * <li>{@code <redis-uri>} argument: an existing database, the migration is triggered by hand,</li>
 * <li>{@code -Deffect=<effect> -Dtrigger=reshard}: a database provisioned by the fault injector with Atomic Slot Migration
 * ({@code -DsetupFile} reuses a saved setup response),</li>
 * <li>{@code -Deffect=<effect> [-Dtrigger=migrate]}: a database created by the fault injector as that effect requires
 * ({@code -Dvariant} selects one of its configurations),</li>
 * <li>otherwise: the endpoint named by {@code -Dendpoint} in the file given by {@code REDIS_ENDPOINTS_CONFIG_PATH}, with one
 * master shard migrated to another node; {@code -Dtrigger=none} runs without a migration.</li>
 * </ul>
 */
final class TestEnvironment {

    final RedisURI uri;

    // null if the migration is triggered by hand, or not at all
    final MigrationScenario scenario;

    private TestEnvironment(RedisURI uri, MigrationScenario scenario) {
        this.uri = uri;
        this.scenario = scenario;
    }

    /**
     * @return the environment, or {@code null} if it is not available; the reason is printed
     */
    static TestEnvironment resolve(String[] args, RunContext run) throws Exception {

        if (args.length == 1) {
            return new TestEnvironment(RedisURI.create(args[0]), null);
        }

        String effect = System.getProperty("effect");

        if (effect != null && "reshard".equals(System.getProperty("trigger"))) {
            String setupFile = System.getProperty("setupFile");
            JsonNode setup = setupFile != null ? JSON.readTree(new File(setupFile))
                    : FaultInjector.http("POST", "/slot-migrate/setup?trigger=reshard&effect=" + effect);

            return new TestEnvironment(FaultInjector.databaseUri(setup), new AsmReshard(run, setup));
        }

        if (effect != null) {
            return createDatabase(effect, System.getProperty("trigger", "migrate"), run);
        }

        String name = System.getProperty("endpoint", "re-single-shard-oss-cluster");
        Endpoint endpoint = Endpoints.DEFAULT.getEndpoint(name);

        if (endpoint == null) {
            out.println("Endpoint '" + name + "' not found. Set REDIS_ENDPOINTS_CONFIG_PATH, or pass a <redis-uri>.");
            return null;
        }

        RedisURI.Builder uri = RedisURI.builder(RedisURI.create(endpoint.getEndpoints().get(0)));
        if (endpoint.getPassword() != null) {
            if (endpoint.getUsername() != null) {
                uri.withAuthentication(endpoint.getUsername(), endpoint.getPassword());
            } else {
                uri.withPassword(endpoint.getPassword().toCharArray());
            }
        }

        return new TestEnvironment(uri.build(), "none".equals(System.getProperty("trigger")) ? null
                : new ShardMigration(run, String.valueOf(endpoint.getBdbId())));
    }

    /**
     * Creates the database the fault injector requires for the effect and trigger.
     */
    private static TestEnvironment createDatabase(String effect, String trigger, RunContext run) throws Exception {

        JsonNode dbConfig = null;

        for (JsonNode candidate : FaultInjector.http("GET", "/slot-migrate?effect=" + effect).path("triggers")) {
            if (trigger.equals(candidate.path("name").asText())) {
                dbConfig = candidate.path("requirements").path(Integer.getInteger("variant", 0)).path("dbconfig");
            }
        }

        if (dbConfig == null || dbConfig.isMissingNode()) {
            out.println("The fault injector offers no trigger '" + trigger + "' for effect '" + effect + "'.");
            return null;
        }

        ObjectNode parameters = JSON.createObjectNode();
        parameters.set("database_config", dbConfig);
        JsonNode database = FaultInjector.action("create_database", parameters);
        out.println("Created database " + dbConfig.path("name").asText() + " (bdb " + database.path("bdb_id").asText() + ", "
                + dbConfig.path("shards_count").asText() + " shards, replication " + dbConfig.path("replication").asText()
                + ")");

        return new TestEnvironment(FaultInjector.databaseUri(database),
                new InjectorSlotMigrate(run, effect, trigger, database.path("bdb_id").asText()));
    }

}
