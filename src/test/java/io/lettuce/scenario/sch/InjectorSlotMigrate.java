/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import static io.lettuce.scenario.sch.Support.JSON;
import static io.lettuce.scenario.sch.Support.abbreviate;
import static io.lettuce.scenario.sch.Support.out;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Produces a slot-migrate effect on a database created for it, with one of the fault injector's non-ASM triggers. The database
 * is deleted afterwards unless {@code -Dteardown=false}.
 */
final class InjectorSlotMigrate implements MigrationScenario {

    private final RunContext run;

    private final String effect;

    private final String trigger;

    private final String bdbId;

    InjectorSlotMigrate(RunContext run, String effect, String trigger, String bdbId) {
        this.run = run;
        this.effect = effect;
        this.trigger = trigger;
        this.bdbId = bdbId;
    }

    @Override
    public void trigger() throws Exception {

        String request = "/slot-migrate?effect=" + effect + "&trigger=" + trigger + "&bdb_id=" + bdbId;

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
        return bdbId;
    }

    @Override
    public void cleanup() throws Exception {

        if (Boolean.parseBoolean(System.getProperty("teardown", "true"))) {
            ObjectNode parameters = JSON.createObjectNode();
            parameters.put("bdb_id", bdbId);
            out.println("Deleted database " + bdbId + ": "
                    + abbreviate(FaultInjector.action("delete_database", parameters).toString(), 200));
        }
    }

}
