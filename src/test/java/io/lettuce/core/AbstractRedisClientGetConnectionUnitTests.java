/*
 * Copyright 2011-Present, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 *
 * This file contains contributions from third-party contributors
 * licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.lettuce.core;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.internal.AsyncCloseable;

/**
 * Verifies that interrupting {@link AbstractRedisClient#getConnection} still closes a connection that completes later.
 *
 * @see <a href="https://github.com/redis/lettuce/issues/4041">Issue 4041</a>
 */
@Tag(UNIT_TEST)
class AbstractRedisClientGetConnectionUnitTests {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final ClientUnderTest client = new ClientUnderTest();

    @AfterEach
    void shutdownClient() {
        client.shutdown(0, 1, TimeUnit.SECONDS);
    }

    @Test
    void interruptsConnectionFutureAndClosesLateConnection() {
        CompletableFuture<CloseTrackingConnection> delayed = new CompletableFuture<>();
        ConnectionFuture<CloseTrackingConnection> future = ConnectionFuture
                .from(InetSocketAddress.createUnresolved("localhost", 6379), delayed);
        CloseTrackingConnection connection = new CloseTrackingConnection();

        awaitInterruptedGet(() -> client.await(future));

        assertThat(connection.closed).isFalse();
        delayed.complete(connection);
        await().atMost(TIMEOUT).untilTrue(connection.closed);
    }

    @Test
    void interruptsCompletableFutureAndClosesLateConnection() {
        CompletableFuture<CloseTrackingConnection> delayed = new CompletableFuture<>();
        CloseTrackingConnection connection = new CloseTrackingConnection();

        awaitInterruptedGet(() -> client.await(delayed));

        assertThat(connection.closed).isFalse();
        delayed.complete(connection);
        await().atMost(TIMEOUT).untilTrue(connection.closed);
    }

    @Test
    void interruptedConnectionThatFailsLaterIsLeftAlone() {
        CompletableFuture<CloseTrackingConnection> delayed = new CompletableFuture<>();

        awaitInterruptedGet(() -> client.await(delayed));

        // nothing to close, and the failure must not surface anywhere
        delayed.completeExceptionally(new RedisConnectionException("failed"));
        assertThat(delayed).isCompletedExceptionally();
    }

    private static void awaitInterruptedGet(Runnable getConnection) {

        AtomicReference<Throwable> thrown = new AtomicReference<>();

        Thread waiter = new Thread(() -> {
            try {
                getConnection.run();
            } catch (Throwable t) {
                thrown.set(t);
            }
        }, "lettuce-getConnection-interrupt");

        waiter.start();
        await().atMost(TIMEOUT).until(() -> {
            Thread.State state = waiter.getState();
            return state == Thread.State.WAITING || state == Thread.State.TIMED_WAITING;
        });
        waiter.interrupt();
        await().atMost(TIMEOUT).until(() -> !waiter.isAlive());

        assertThat(thrown.get()).isInstanceOf(RedisConnectionException.class);
        assertThat(thrown.get()).hasCauseInstanceOf(InterruptedException.class);
    }

    static final class ClientUnderTest extends AbstractRedisClient {

        ClientUnderTest() {
            super(null);
        }

        <T extends AsyncCloseable> T await(ConnectionFuture<T> future) {
            return getConnection(future);
        }

        <T extends AsyncCloseable> T await(CompletableFuture<T> future) {
            return getConnection(future);
        }

    }

    static final class CloseTrackingConnection implements AsyncCloseable {

        final AtomicBoolean closed = new AtomicBoolean();

        @Override
        public CompletableFuture<Void> closeAsync() {
            closed.set(true);
            return CompletableFuture.completedFuture(null);
        }

    }

}
