/*
 * Copyright 2011-Present, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.protocol;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.resource.ClientResources;

/**
 * Cost of one command through the whole driver and a real socket: a {@link RedisClient} sends a synchronous GET over
 * localhost to {@link LocalhostRedis}, a stand-in for Redis in the same JVM, and waits for the reply. Compared with
 * {@link CommandPathBenchmark}, which measures Lettuce's own work in memory, it shows the scale of a whole command:
 * Netty, the operating system's network stack and the thread hand-offs. The {@link Setting} picks the client resources.
 */
// as CommandPathBenchmark: keep the JIT from removing short-lived objects in some forks only
@Fork(jvmArgsAppend = "-XX:-EliminateAllocations")
// 5 one-second warm-up iterations: over 100,000 round trips, enough for the JIT, and 5 s less per fork
@Warmup(iterations = 5, time = 1)
@State(Scope.Benchmark)
public class LocalhostCommandBenchmark {

    private static final byte[] KEY = "key".getBytes();

    // no values: JMH runs every constant; pick one with -p setting=TRACING
    @Param
    private Setting setting;

    private LocalhostRedis redis;

    private ClientResources resources;

    private RedisClient client;

    private StatefulRedisConnection<byte[], byte[]> connection;

    private RedisCommands<byte[], byte[]> sync;

    @Setup
    public void setup() throws Exception {

        redis = new LocalhostRedis();
        resources = setting.createForClient();
        client = RedisClient.create(resources, RedisURI.create("localhost", redis.port()));
        // RESP2 without a PING: the stand-in needs to answer only GET and the CLIENT commands of the handshake
        client.setOptions(ClientOptions.builder().protocolVersion(ProtocolVersion.RESP2).pingBeforeActivateConnection(false).build());
        connection = client.connect(ByteArrayCodec.INSTANCE);
        sync = connection.sync();

        byte[] value = sync.get(KEY);

        if (value == null || !"value".equals(new String(value))) {
            throw new IllegalStateException("GET over localhost did not return the value");
        }

        setting.verify();
    }

    @TearDown
    public void tearDown() throws Exception {
        connection.close();
        client.shutdown();
        resources.shutdown().get();
        redis.close();
    }

    @Benchmark
    public byte[] syncGet() {
        return sync.get(KEY);
    }

}
