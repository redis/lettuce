/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

/**
 * Cluster and connection events counted per client.
 */
enum EventKind {

    MOVED, ASK, TOPOLOGY_CHANGED, DISCONNECTED, RECONNECT_FAILED

}
