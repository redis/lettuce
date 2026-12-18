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
package io.lettuce.core.failover;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.RedisConnectionException;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.failover.api.MultiDbConnectionFuture;
import io.lettuce.core.failover.api.StatefulRedisMultiDbConnection;
import io.lettuce.core.failover.api.StatefulRedisMultiDbPubSubConnection;

/**
 * Verifies that interrupting {@link MultiDbClientImpl#connect} and {@link MultiDbClientImpl#connectPubSub} still closes a
 * connection that completes later.
 *
 * @see <a href="https://github.com/redis/lettuce/issues/4041">Issue 4041</a>
 */
@Tag(UNIT_TEST)
class MultiDbClientInterruptedConnectUnitTests {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final RedisCodec<String, String> codec = StringCodec.UTF8;

    @Test
    @SuppressWarnings("unchecked")
    void connectClosesLateConnectionAfterInterrupt() {

        StatefulRedisMultiDbConnection<String, String> connection = mock(StatefulRedisMultiDbConnection.class);
        when(connection.closeAsync()).thenReturn(CompletableFuture.completedFuture(null));
        CompletableFuture<StatefulRedisMultiDbConnection<String, String>> delayed = new CompletableFuture<>();

        MultiDbClientImpl client = mock(MultiDbClientImpl.class);
        when(client.connect(any(RedisCodec.class))).thenCallRealMethod();
        when(client.connectAsync(any(RedisCodec.class))).thenReturn(MultiDbConnectionFuture.from(delayed));

        assertInterruptedThenClosed(() -> client.connect(codec), delayed, connection);
    }

    @Test
    @SuppressWarnings("unchecked")
    void connectPubSubClosesLateConnectionAfterInterrupt() {

        StatefulRedisMultiDbPubSubConnection<String, String> connection = mock(StatefulRedisMultiDbPubSubConnection.class);
        when(connection.closeAsync()).thenReturn(CompletableFuture.completedFuture(null));
        CompletableFuture<StatefulRedisMultiDbPubSubConnection<String, String>> delayed = new CompletableFuture<>();

        MultiDbClientImpl client = mock(MultiDbClientImpl.class);
        when(client.connectPubSub(any(RedisCodec.class))).thenCallRealMethod();
        when(client.connectPubSubAsync(any(RedisCodec.class))).thenReturn(MultiDbConnectionFuture.from(delayed));

        assertInterruptedThenClosed(() -> client.connectPubSub(codec), delayed, connection);
    }

    private static <C extends io.lettuce.core.internal.AsyncCloseable> void assertInterruptedThenClosed(Supplier<?> connect,
            CompletableFuture<? super C> delayed, C connection) {

        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread waiter = new Thread(() -> {
            try {
                connect.get();
            } catch (Throwable t) {
                thrown.set(t);
            }
        }, "lettuce-multidb-interrupt");

        waiter.start();
        await().atMost(TIMEOUT).until(() -> {
            Thread.State state = waiter.getState();
            return state == Thread.State.WAITING || state == Thread.State.TIMED_WAITING;
        });
        waiter.interrupt();
        await().atMost(TIMEOUT).until(() -> !waiter.isAlive());

        assertThat(thrown.get()).isInstanceOf(RedisConnectionException.class);
        assertThat(thrown.get()).hasCauseInstanceOf(InterruptedException.class);
        verify(connection, never()).closeAsync();

        delayed.complete(connection);
        await().atMost(TIMEOUT).untilAsserted(() -> verify(connection).closeAsync());
    }

}
