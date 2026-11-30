/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.abbreviate;
import static io.lettuce.scenario.sch.Support.out;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Moves slots between master shards of a database provisioned by the fault injector (Atomic Slot Migration, trigger
 * {@code reshard}). The database is deleted afterwards unless {@code -Dteardown=false}.
 */
final class AsmReshard implements MigrationScenario {

    private final RunContext run;

    private final JsonNode setup;

    AsmReshard(RunContext run, JsonNode setup) {
        this.run = run;
        this.setup = setup;
        out.println("ASM database " + setup.path("db_name").asText() + " (bdb " + setup.path("bdb_id").asText() + ", setup "
                + setup.path("setup_id").asText() + ")");
    }

    @Override
    public void trigger() throws Exception {

        String request = "/slot-migrate?trigger=reshard&effect=" + setup.path("effect").asText() + "&setup_id="
                + setup.path("setup_id").asText() + "&slot_count=" + Integer.getInteger("slotCount", 2000);

        run.timeline.add("POST " + request);
        JsonNode response = FaultInjector.http("POST", request);
        out.println("Slot migration requested: " + abbreviate(response.toString(), 300));

        if (response.hasNonNull("action_id")) {
            JsonNode result = FaultInjector.awaitAction(response.path("action_id").asText());
            run.timeline.add("slot migration action " + result.path("status").asText() + ": "
                    + abbreviate(result.path("status").asText().equals("success") ? result.path("output").toString()
                            : result.path("error").toString(), 200));
        }
    }

    @Override
    public String bdbId() {
        return setup.path("bdb_id").asText();
    }

    @Override
    public void cleanup() throws Exception {

        if (Boolean.parseBoolean(System.getProperty("teardown", "true"))) {
            out.println("Teardown: " + abbreviate(
                    FaultInjector.http("POST", "/slot-migrate/teardown?setup_id=" + setup.path("setup_id").asText()).toString(),
                    300));
        }
    }

}
