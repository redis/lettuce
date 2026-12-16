/*
 * Copyright 2011-Present, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.protocol;

import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.RedisChannelWriter;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.StatefulRedisConnectionImpl;
import io.lettuce.core.api.async.RedisAsyncCommands;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.resource.ClientResources;
import io.netty.buffer.ByteBuf;

/**
 * Cost of one command on the whole command path, in memory: the async API, the connection's dispatch, a real
 * {@link CommandHandler} and the reply decoder. The writer hands each command straight to the handler and feeds it a canned
 * reply, so there is no socket, no event loop and no other thread: the whole command runs on the benchmark thread, and
 * {@code -prof gc} counts all of its allocations. The {@link Setting} picks the client resources, for example with tracing.
 * <p>
 * Run with allocation per operation:
 *
 * <pre>
 * java -cp ... org.openjdk.jmh.Main CommandPathBenchmark -prof gc
 * </pre>
 */
// keep the JIT from removing short-lived objects in some forks only, so bytes per operation are exact in every fork
@Fork(jvmArgsAppend = "-XX:-EliminateAllocations")
// 10 one-second warm-up iterations: millions of calls, so the JIT has compiled the whole path
@Warmup(iterations = 10, time = 1)
@State(Scope.Benchmark)
public class CommandPathBenchmark {

    private static final ClientOptions OPTIONS = ClientOptions.create();

    private static final EmptyContext CONTEXT = new EmptyContext();

    private static final byte[] KEY = "key".getBytes();

    private static final byte[] REPLY = "$5\r\nvalue\r\n".getBytes();

    // no values: JMH runs every constant; pick one with -p setting=TRACING
    @Param
    private Setting setting;

    private CommandHandler commandHandler;

    private ByteBuf reply;

    private StatefulRedisConnectionImpl<byte[], byte[]> connection;

    private RedisAsyncCommands<byte[], byte[]> async;

    @Setup
    public void setup() throws Exception {

        ClientResources resources = setting.create();
        DefaultEndpoint endpoint = new DefaultEndpoint(OPTIONS, resources);

        commandHandler = new CommandHandler(OPTIONS, resources, endpoint);
        commandHandler.channelRegistered(CONTEXT);
        commandHandler.setState(CommandHandler.LifecycleState.CONNECTED);

        reply = CONTEXT.alloc().directBuffer();
        reply.writeBytes(REPLY);

        connection = new StatefulRedisConnectionImpl<>(new InMemoryWriter(resources), endpoint, ByteArrayCodec.INSTANCE,
                Duration.ofSeconds(5));

        // activate as a real connection does, so per-connection state (such as the tracing endpoint) is built once
        endpoint.setConnectionFacade(connection);
        commandHandler.channelActive(CONTEXT);
        async = connection.async();

        // the reply must complete the command on the calling thread, or the benchmark measures nothing
        RedisFuture<byte[]> check = async.get(KEY);

        if (!check.isDone() || !"value".equals(new String(check.get()))) {
            throw new IllegalStateException("GET did not complete in memory: " + check);
        }

        setting.verify();
    }

    @TearDown
    public void tearDown() throws Exception {
        commandHandler.channelUnregistered(CONTEXT);
        reply.release();
    }

    @Benchmark
    public RedisFuture<byte[]> asyncGet() {
        return async.get(KEY);
    }

    /**
     * Hands each command to the {@link CommandHandler} and feeds it the canned reply at once.
     */
    private class InMemoryWriter implements RedisChannelWriter {

        private final ClientResources resources;

        private final EmptyPromise promise = new EmptyPromise();

        InMemoryWriter(ClientResources resources) {
            this.resources = resources;
        }

        @Override
        public <K, V, T> RedisCommand<K, V, T> write(RedisCommand<K, V, T> command) {

            try {
                commandHandler.write(CONTEXT, command, promise);

                int index = reply.readerIndex();
                reply.retain();
                commandHandler.channelRead(CONTEXT, reply);
                reply.readerIndex(index);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }

            return command;
        }

        @Override
        public <K, V> Collection<RedisCommand<K, V, ?>> write(Collection<? extends RedisCommand<K, V, ?>> commands) {

            for (RedisCommand<K, V, ?> command : commands) {
                write(command);
            }

            return (Collection) commands;
        }

        @Override
        public void close() {
        }

        @Override
        public CompletableFuture<Void> closeAsync() {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void setConnectionFacade(ConnectionFacade connection) {
        }

        @Override
        public ClientResources getClientResources() {
            return resources;
        }

        @Override
        public void setAutoFlushCommands(boolean autoFlush) {
        }

        @Override
        public void flushCommands() {
        }

    }

}
