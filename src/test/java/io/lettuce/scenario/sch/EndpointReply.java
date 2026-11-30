/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

/**
 * What one master endpoint answered to a direct probe.
 */
enum EndpointReply {

    OK, MOVED, OTHER_ERROR, TIMEOUT, NOT_CONNECTED

}
