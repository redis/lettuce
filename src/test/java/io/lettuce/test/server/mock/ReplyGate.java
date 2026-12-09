/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.test.server.mock;

import java.util.concurrent.CompletableFuture;

/**
 * Lets a test decide when a {@link MockRedisServer} carries on with a rule: the rule stops at
 * {@link MockRedisServer.Stubbing#waitFor(ReplyGate)} until the test calls {@link #open()}.
 *
 * <pre>
 * 
 * {
 *     &#64;code
 *     ReplyGate gate = new ReplyGate();
 *     server.when("GET").once().waitFor(gate).reply(Resp.bulk("value"));
 *     // ... the reply is held back ...
 *     gate.open();
 * }
 * </pre>
 *
 * A gate opens once and stays open. The same gate can be used by several rules and servers to release them together.
 */
public class ReplyGate {

    private final CompletableFuture<Void> opened = new CompletableFuture<>();

    /**
     * Let the connections waiting for this gate carry on. Connections that reach the gate later do not wait.
     */
    public void open() {
        opened.complete(null);
    }

    void whenOpen(Runnable action) {
        opened.thenRun(action);
    }

}
