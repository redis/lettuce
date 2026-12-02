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

import java.net.InetSocketAddress;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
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

    private final ClientUnderTest client = new ClientUnderTest();

    @AfterEach
    void shutdownClient() {
        client.shutdown(0, 1, TimeUnit.SECONDS);
    }

    @Test
    void interruptsConnectionFutureAndClosesLateConnection() throws Exception {
        CompletableFuture<CloseTrackingConnection> delayed = new CompletableFuture<>();
        ConnectionFuture<CloseTrackingConnection> future = ConnectionFuture
                .from(InetSocketAddress.createUnresolved("localhost", 6379), delayed);
        CloseTrackingConnection connection = new CloseTrackingConnection();

        awaitInterruptedGet(() -> client.await(future));

        delayed.complete(connection);
        assertThat(connection.awaitClosed()).isTrue();
    }

    @Test
    void interruptsCompletableFutureAndClosesLateConnection() throws Exception {
        CompletableFuture<CloseTrackingConnection> delayed = new CompletableFuture<>();
        CloseTrackingConnection connection = new CloseTrackingConnection();

        awaitInterruptedGet(() -> client.await(delayed));

        delayed.complete(connection);
        assertThat(connection.awaitClosed()).isTrue();
    }

    private static void awaitInterruptedGet(Runnable getConnection) throws InterruptedException {

        AtomicReference<Throwable> thrown = new AtomicReference<>();
        CountDownLatch started = new CountDownLatch(1);

        Thread waiter = new Thread(() -> {
            started.countDown();
            try {
                getConnection.run();
            } catch (Throwable t) {
                thrown.set(t);
            }
        }, "lettuce-getConnection-interrupt");

        waiter.start();
        assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
        waitUntilBlocked(waiter);
        waiter.interrupt();
        waiter.join(TimeUnit.SECONDS.toMillis(2));

        assertThat(waiter.isAlive()).isFalse();
        assertThat(thrown.get()).isInstanceOf(RedisConnectionException.class);
        assertThat(thrown.get()).hasCauseInstanceOf(InterruptedException.class);
    }

    private static void waitUntilBlocked(Thread thread) throws InterruptedException {

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (System.nanoTime() < deadline) {
            Thread.State state = thread.getState();
            if (state == Thread.State.WAITING || state == Thread.State.TIMED_WAITING) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("waiter thread did not block in getConnection, state=" + thread.getState());
    }

    static final class ClientUnderTest extends AbstractRedisClient {

        ClientUnderTest() {
            super(null);
        }

        <T> T await(ConnectionFuture<T> future) {
            return getConnection(future);
        }

        <T> T await(CompletableFuture<T> future) {
            return getConnection(future);
        }

    }

    static final class CloseTrackingConnection implements AutoCloseable, AsyncCloseable {

        private final CountDownLatch closed = new CountDownLatch(1);

        private final AtomicBoolean closeCalled = new AtomicBoolean();

        @Override
        public void close() {
            closeCalled.set(true);
            closed.countDown();
        }

        @Override
        public CompletableFuture<Void> closeAsync() {
            closeCalled.set(true);
            closed.countDown();
            return CompletableFuture.completedFuture(null);
        }

        boolean awaitClosed() throws InterruptedException {
            return closed.await(2, TimeUnit.SECONDS) && closeCalled.get();
        }

    }

}
