/*
 * Copyright (c) 2026-Present, Redis Ltd.
 * All rights reserved.
 *
 * SPDX-License-Identifier: MIT
 */
package io.lettuce.core.timeseries;

import static io.lettuce.TestTags.INTEGRATION_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.extension.ExtendWith;

import io.lettuce.core.Range;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisCommandTimeoutException;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import io.lettuce.core.timeseries.arguments.TsReadArgs;
import io.lettuce.test.LettuceExtension;
import io.lettuce.test.condition.EnabledOnCommand;

/**
 * TS.READ with BLOCK (Redis 8.10+), from the client's side: a blocking read on its own connection receives the reply when a
 * second connection writes, and a command timeout shorter than the block time fails the call and leaves the connection usable.
 * Every test opens its own reader connection and, where a write must wake the reader, a second producer connection, and closes
 * both at the end. The producer waits until the server reports the reader as blocked ({@code CLIENT LIST}, flag {@code b})
 * before it writes, so no test relies on a sleep.
 *
 * @author Aleksandar Todorov
 */
@Tag(INTEGRATION_TEST)
@ExtendWith(LettuceExtension.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@EnabledOnCommand("TS.ADD")
public class RedisTimeSeriesBlockingIntegrationTests {

    private static final String KEY = "{ts}:BLOCK";

    private final RedisClient client;

    private StatefulRedisConnection<String, String> reader;

    private StatefulRedisConnection<String, String> producer;

    @Inject
    RedisTimeSeriesBlockingIntegrationTests(RedisClient client) {
        this.client = client;
    }

    @BeforeEach
    void connect() {
        reader = client.connect();
        producer = client.connect();
        producer.sync().flushall();
    }

    @AfterEach
    void close() {
        reader.close();
        producer.close();
    }

    /**
     * Wait until the server reports the client {@code clientId} as blocked in TS.READ. Polls {@code CLIENT LIST} on the
     * producer connection every 10 ms; fails after 5 s.
     */
    private void awaitBlocked(long clientId) throws InterruptedException {

        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            String line = producer.sync().clientList().trim();
            for (String client : line.split("\\r?\\n")) {
                if (client.startsWith("id=" + clientId + " ") && client.contains(" flags=b ")
                        && client.contains(" cmd=ts.read ")) {
                    return;
                }
            }
            Thread.sleep(10);
        }
        throw new AssertionError("Reader " + clientId + " did not block in TS.READ");
    }

    /**
     * Scenario F06: {@code newSamples()} with BLOCK on a dedicated connection is woken by a TS.ADD from a second connection;
     * the reply holds exactly the new sample and arrives before the block time ends. Key {@code {ts}:BLOCK}.
     */
    @Test
    @EnabledOnCommand("TS.READ")
    void wokenByWrite() throws Exception {

        RedisCommands<String, String> sync = producer.sync();
        sync.tsCreate(KEY);
        sync.tsAdd(KEY, 1000L, 1.0);
        long readerId = reader.sync().clientId();

        CountDownLatch done = new CountDownLatch(1);
        RedisFuture<List<TsSample>> read = reader.async().tsRead(KEY, TsReadOffset.newSamples(),
                new TsReadArgs().block(3000, 1));
        read.thenRun(done::countDown);

        awaitBlocked(readerId);
        long written = System.nanoTime();
        sync.tsAdd(KEY, 5000L, 5.0);

        assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - written)).isLessThan(2000);
        assertThat(read.get()).containsExactly(TsSample.of(5000, 5.0));
    }

    /**
     * Scenario F10: a command timeout shorter than the block time fails the call with {@link RedisCommandTimeoutException}; the
     * connection stays usable, and the next command on it gets its own reply.
     */
    @Test
    @EnabledOnCommand("TS.READ")
    void commandTimeoutShorterThanBlock() {

        producer.sync().tsCreate(KEY);
        producer.sync().tsAdd(KEY, 1000L, 1.0);

        reader.setTimeout(Duration.ofMillis(200));
        assertThatThrownBy(() -> reader.sync().tsRead(KEY, TsReadOffset.newSamples(), new TsReadArgs().block(1500, 1)))
                .isInstanceOf(RedisCommandTimeoutException.class);

        reader.setTimeout(Duration.ofSeconds(10));
        assertThat(reader.sync().tsGet(KEY)).isEqualTo(TsSample.of(1000, 1.0));
        assertThat(reader.sync().tsRange(KEY, Range.unbounded())).containsExactly(TsSample.of(1000, 1.0));
        assertThat(reader.sync().ping()).isEqualTo("PONG");
    }

}
