/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.test.server.mock;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.output.StringListOutput;
import io.lettuce.core.protocol.ProtocolVersion;
import io.lettuce.core.protocol.RedisStateMachine;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.util.concurrent.DefaultThreadFactory;

/**
 * Scripted Redis stand-in for tests that need replies and push messages at an exact moment.
 * <p>
 * Answers the handshake ({@code HELLO 3}, {@code CLIENT ...}) and a few commands with canned RESP3 replies. A test scripts the
 * server with rules: {@link #when(String, String...)} picks the commands and the returned {@link Stubbing} lists what the
 * server does for them, in order: reply, send a push message, wait:
 *
 * <pre>
 * {@code
 * server.when("CLIENT", "MAINT_NOTIFICATIONS").reply(Resp.OK).push(migrating);
 * server.when("GET").once().delay(Duration.ofMillis(200)).reply(Resp.bulk("value"));
 * server.when("GET").once().delayUntil(released).reply(Resp.bulk("value"));
 * }
 * </pre>
 *
 * The rule defined last wins. A connection handles its commands one after the other, so a rule that waits also keeps back the
 * replies to the commands that follow on that connection. All connections are served by one thread.
 * <p>
 * The replies are hand-written and not checked against a real server.
 */
public class MockRedisServer implements AutoCloseable {

    private static final String HELLO_REPLY = "%7\r\n" + Resp.bulk("server") + Resp.bulk("redis") + Resp.bulk("version")
            + Resp.bulk("8.0.0") + Resp.bulk("proto") + ":3\r\n" + Resp.bulk("id") + ":1\r\n" + Resp.bulk("mode")
            + Resp.bulk("standalone") + Resp.bulk("role") + Resp.bulk("master") + Resp.bulk("modules") + "*0\r\n";

    private final EventLoopGroup group = new NioEventLoopGroup(1, new DefaultThreadFactory("mock-redis", true));

    private final List<Stubbing> rules = new CopyOnWriteArrayList<>();

    private final List<List<String>> received = new CopyOnWriteArrayList<>();

    private final List<Channel> clients = new CopyOnWriteArrayList<>();

    private final Channel serverChannel;

    private MockRedisServer() throws InterruptedException {

        when("HELLO").reply(HELLO_REPLY);
        when("CLIENT").reply(Resp.OK);
        when("PING").reply("+PONG\r\n");
        when("SET").reply(Resp.OK);
        when("GET").reply(Resp.NULL);

        ServerBootstrap bootstrap = new ServerBootstrap().group(group).channel(NioServerSocketChannel.class)
                .childHandler(new ChannelInitializer<SocketChannel>() {

                    @Override
                    protected void initChannel(SocketChannel ch) {
                        clients.add(ch);
                        ch.closeFuture().addListener(f -> clients.remove(ch));
                        ch.pipeline().addLast(new CommandDecoder(), new Client());
                    }

                });

        this.serverChannel = bootstrap.bind("127.0.0.1", 0).sync().channel();
    }

    /**
     * Start a server on a free local port.
     */
    public static MockRedisServer start() {
        try {
            return new MockRedisServer();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    public int getPort() {
        return ((InetSocketAddress) serverChannel.localAddress()).getPort();
    }

    /**
     * @return {@code host:port} as announced by a {@code MOVING} notification.
     */
    public String getAddress() {
        return "127.0.0.1:" + getPort();
    }

    /**
     * Define what the server does for a command. Name and arguments are compared ignoring case; the arguments are the leading
     * ones, e.g. {@code when("CLIENT", "SETINFO")}.
     */
    public Stubbing when(String command, String... arguments) {

        Stubbing stubbing = new Stubbing(command, arguments);
        rules.add(stubbing);
        return stubbing;
    }

    /**
     * Send RESP3 text, typically a push message, to all connected clients right away, ahead of anything a rule keeps back.
     */
    public void push(String resp) {
        onServerThread(
                () -> clients.forEach(client -> client.writeAndFlush(Unpooled.copiedBuffer(resp, StandardCharsets.UTF_8))));
    }

    /**
     * @return how often a command was received. Name and leading arguments are compared as in {@link #when(String, String...)},
     *         e.g. {@code received("CLIENT", "SETINFO")}.
     */
    public long received(String command, String... arguments) {
        return received.stream().filter(it -> matches(it, command, arguments)).count();
    }

    @Override
    public void close() {
        serverChannel.close();
        clients.forEach(Channel::close);
        group.shutdownGracefully(0, 0, TimeUnit.MILLISECONDS);
    }

    private void onServerThread(Runnable task) {
        group.next().submit(task).syncUninterruptibly();
    }

    private static boolean matches(List<String> received, String command, String... arguments) {

        if (received.size() <= arguments.length || !received.get(0).equalsIgnoreCase(command)) {
            return false;
        }

        for (int i = 0; i < arguments.length; i++) {
            if (!received.get(i + 1).equalsIgnoreCase(arguments[i])) {
                return false;
            }
        }
        return true;
    }

    private Stubbing find(List<String> command) {

        for (int i = rules.size() - 1; i >= 0; i--) {
            if (rules.get(i).matches(command)) {
                return rules.get(i);
            }
        }
        return null;
    }

    /**
     * What the server does for the commands of one rule. The steps run in the order they were added.
     */
    public static class Stubbing {

        private final String command;

        private final String[] arguments;

        private final List<Consumer<Client>> steps = new CopyOnWriteArrayList<>();

        private volatile boolean once;

        private volatile boolean used;

        private Stubbing(String command, String... arguments) {
            this.command = command;
            this.arguments = arguments;
        }

        /**
         * Send RESP3 text as the reply.
         */
        public Stubbing reply(String resp) {
            return reply(() -> resp);
        }

        /**
         * Send RESP3 text as the reply. The text is asked for when the reply is due.
         */
        public Stubbing reply(Supplier<String> resp) {
            steps.add(client -> client.write(resp.get()));
            return this;
        }

        /**
         * Send a push message to the client. Sent in one write with the steps next to it.
         */
        public Stubbing push(String resp) {
            return reply(resp);
        }

        /**
         * Wait before the next step.
         */
        public Stubbing delay(Duration delay) {
            steps.add(client -> client.pause(delay));
            return this;
        }

        /**
         * Wait before the next step until the stage completes.
         */
        public Stubbing delayUntil(CompletionStage<?> released) {
            steps.add(client -> client.pause(released));
            return this;
        }

        /**
         * Apply the rule to the next match only; after that the rules defined before it apply again.
         */
        public Stubbing once() {
            once = true;
            return this;
        }

        private boolean matches(List<String> received) {
            return !(once && used) && MockRedisServer.matches(received, command, arguments);
        }

    }

    /**
     * One client connection. Runs the steps of its commands in order and stops while a step waits.
     */
    private class Client extends ChannelInboundHandlerAdapter {

        private final Queue<Runnable> pending = new ArrayDeque<>();

        private Channel channel;

        private boolean paused;

        @Override
        public void channelActive(ChannelHandlerContext ctx) {
            channel = ctx.channel();
        }

        @Override
        @SuppressWarnings("unchecked")
        public void channelRead(ChannelHandlerContext ctx, Object msg) {

            List<String> command = (List<String>) msg;
            received.add(command);

            Stubbing stubbing = find(command);
            if (stubbing == null) {
                pending.add(() -> write("-ERR unknown command '" + command.get(0) + "'\r\n"));
            } else {
                stubbing.used = true;
                for (Consumer<Client> step : stubbing.steps) {
                    pending.add(() -> step.accept(this));
                }
            }
            proceed();
        }

        private void proceed() {

            Runnable step;
            while (!paused && (step = pending.poll()) != null) {
                step.run();
            }
            channel.flush();
        }

        private void write(String resp) {
            channel.write(Unpooled.copiedBuffer(resp, StandardCharsets.UTF_8));
        }

        private void pause(Duration delay) {
            paused = true;
            channel.eventLoop().schedule(this::resume, delay.toMillis(), TimeUnit.MILLISECONDS);
        }

        private void pause(CompletionStage<?> released) {
            paused = true;
            released.whenComplete((result, failure) -> channel.eventLoop().execute(this::resume));
        }

        private void resume() {
            paused = false;
            proceed();
        }

    }

    /**
     * Decodes commands, which clients send as RESP arrays of bulk strings.
     */
    private static class CommandDecoder extends ByteToMessageDecoder {

        private final RedisStateMachine stateMachine = new RedisStateMachine();

        private StringListOutput<String, String> command = new StringListOutput<>(StringCodec.UTF8);

        CommandDecoder() {
            stateMachine.setProtocolVersion(ProtocolVersion.RESP3);
        }

        @Override
        protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {

            while (stateMachine.decode(in, command)) {
                out.add(command.get());
                command = new StringListOutput<>(StringCodec.UTF8);
            }
        }

        @Override
        protected void handlerRemoved0(ChannelHandlerContext ctx) {
            stateMachine.close();
        }

    }

}
