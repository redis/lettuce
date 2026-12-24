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
package io.lettuce.core.protocol;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.*;
import static org.assertj.core.api.Fail.fail;
import static org.mockito.AdditionalMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.eq;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.KeyValue;
import io.lettuce.core.RedisConnectionException;
import io.lettuce.core.RedisException;
import io.lettuce.core.RedisReactiveCommandsImpl;
import io.lettuce.core.TransactionResult;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.push.PushListener;
import io.lettuce.core.api.push.PushMessage;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.metrics.CommandLatencyCollector;
import io.lettuce.core.output.KeyValueListOutput;
import io.lettuce.core.output.MapOutput;
import io.lettuce.core.output.MultiOutput;
import io.lettuce.core.output.StatusOutput;
import io.lettuce.core.output.ValueListOutput;
import io.lettuce.core.output.ValueOutput;
import io.lettuce.core.pubsub.PubSubCommandHandler;
import io.lettuce.core.pubsub.PubSubEndpoint;
import io.lettuce.core.resource.ClientResources;
import io.lettuce.core.tracing.Tracing;
import io.lettuce.test.Delay;
import io.lettuce.test.ReflectionTestUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelConfig;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import io.netty.channel.DefaultChannelPromise;
import io.netty.channel.EventLoop;
import io.netty.util.concurrent.ImmediateEventExecutor;
import reactor.test.StepVerifier;

/**
 * Unit tests for {@link CommandHandler}.
 *
 * @author Mark Paluch
 * @author Jongyeol Choi
 * @author Gavin Cook
 * @author Shaphan
 * @author Jinsu Hong
 */
@Tag(UNIT_TEST)
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CommandHandlerUnitTests {

    private Queue<RedisCommand<String, String, ?>> stack;

    private CommandHandler sut;

    private final Command<String, String, String> command = new Command<>(CommandType.APPEND,
            new StatusOutput<>(StringCodec.UTF8), null);

    @Mock
    private ChannelHandlerContext context;

    @Mock
    private Channel channel;

    @Mock
    private ChannelConfig config;

    @Mock
    private ChannelPipeline pipeline;

    @Mock
    private EventLoop eventLoop;

    @Mock
    private ClientResources clientResources;

    @Mock
    private Endpoint endpoint;

    @Mock
    private PushListener listener;

    @Mock
    private ChannelPromise promise;

    @Mock
    private CommandLatencyCollector latencyCollector;

    @BeforeAll
    static void beforeClass() {
        LoggerContext ctx = (LoggerContext) LogManager.getContext();
        Configuration config = ctx.getConfiguration();
        LoggerConfig loggerConfig = config.getLoggerConfig(CommandHandler.class.getName());
        loggerConfig.setLevel(Level.ALL);
    }

    @AfterAll
    static void afterClass() {
        LoggerContext ctx = (LoggerContext) LogManager.getContext();
        Configuration config = ctx.getConfiguration();
        LoggerConfig loggerConfig = config.getLoggerConfig(CommandHandler.class.getName());
        loggerConfig.setLevel(null);
    }

    @BeforeEach
    void before() throws Exception {

        when(context.channel()).thenReturn(channel);
        when(context.alloc()).thenReturn(ByteBufAllocator.DEFAULT);
        when(channel.pipeline()).thenReturn(pipeline);
        when(channel.eventLoop()).thenReturn(eventLoop);
        when(channel.remoteAddress()).thenReturn(new InetSocketAddress(Inet4Address.getLocalHost(), 1234));
        when(channel.localAddress()).thenReturn(new InetSocketAddress(Inet4Address.getLocalHost(), 1234));
        when(channel.config()).thenReturn(config);
        when(eventLoop.submit(any(Runnable.class))).thenAnswer(invocation -> {
            Runnable r = (Runnable) invocation.getArguments()[0];
            r.run();
            return null;
        });

        when(latencyCollector.isEnabled()).thenReturn(true);
        when(clientResources.commandLatencyRecorder()).thenReturn(latencyCollector);
        when(clientResources.tracing()).thenReturn(Tracing.disabled());
        when(endpoint.getPushListeners()).thenReturn(Collections.singleton(listener));

        sut = new CommandHandler(ClientOptions.create(), clientResources, endpoint);
        stack = (Queue) ReflectionTestUtils.getField(sut, "stack");
    }

    @Test
    void testExceptionChannelActive() throws Exception {
        sut.setState(CommandHandler.LifecycleState.ACTIVE);

        sut.channelActive(context);
        sut.exceptionCaught(context, new Exception());
    }

    @Test
    void testIOExceptionChannelActive() throws Exception {
        sut.setState(CommandHandler.LifecycleState.ACTIVE);

        sut.channelActive(context);
        sut.exceptionCaught(context, new IOException("Connection timed out"));
    }

    @Test
    void testExceptionChannelInactive() throws Exception {
        sut.setState(CommandHandler.LifecycleState.DISCONNECTED);
        sut.exceptionCaught(context, new Exception());
        verify(context, never()).fireExceptionCaught(any(Exception.class));
    }

    @Test
    void testExceptionWithQueue() throws Exception {
        sut.setState(CommandHandler.LifecycleState.ACTIVE);
        stack.clear();

        sut.channelActive(context);

        stack.add(command);
        sut.exceptionCaught(context, new Exception());

        assertThat(stack).isEmpty();
        command.get();

        assertThat((Object) ReflectionTestUtils.getField(command, "exception")).isNotNull();
    }

    @Test
    void testExceptionWhenClosed() throws Exception {

        sut.setState(CommandHandler.LifecycleState.CLOSED);

        sut.exceptionCaught(context, new Exception());
        verifyNoInteractions(context);
    }

    @Test
    void isConnectedShouldReportFalseForNOT_CONNECTED() {

        sut.setState(CommandHandler.LifecycleState.NOT_CONNECTED);
        assertThat(sut.isConnected()).isFalse();
    }

    @Test
    void isConnectedShouldReportFalseForREGISTERED() {

        sut.setState(CommandHandler.LifecycleState.REGISTERED);
        assertThat(sut.isConnected()).isFalse();
    }

    @Test
    void isConnectedShouldReportTrueForCONNECTED() {

        sut.setState(CommandHandler.LifecycleState.CONNECTED);
        assertThat(sut.isConnected()).isTrue();
    }

    @Test
    void isConnectedShouldReportTrueForACTIVATING() {

        sut.setState(CommandHandler.LifecycleState.ACTIVATING);
        assertThat(sut.isConnected()).isTrue();
    }

    @Test
    void isConnectedShouldReportTrueForACTIVE() {

        sut.setState(CommandHandler.LifecycleState.ACTIVE);
        assertThat(sut.isConnected()).isTrue();
    }

    @Test
    void isConnectedShouldReportFalseForDISCONNECTED() {

        sut.setState(CommandHandler.LifecycleState.DISCONNECTED);
        assertThat(sut.isConnected()).isFalse();
    }

    @Test
    void isConnectedShouldReportFalseForDEACTIVATING() {

        sut.setState(CommandHandler.LifecycleState.DEACTIVATING);
        assertThat(sut.isConnected()).isFalse();
    }

    @Test
    void isConnectedShouldReportFalseForDEACTIVATED() {

        sut.setState(CommandHandler.LifecycleState.DEACTIVATED);
        assertThat(sut.isConnected()).isFalse();
    }

    @Test
    void isConnectedShouldReportFalseForCLOSED() {

        sut.setState(CommandHandler.LifecycleState.CLOSED);
        assertThat(sut.isConnected()).isFalse();
    }

    @Test
    void shouldNotWriteCancelledCommand() throws Exception {

        command.cancel();
        sut.write(context, command, promise);

        verifyNoInteractions(context);
        assertThat(stack).isEmpty();

        verify(promise).trySuccess();
    }

    @Test
    void shouldNotWriteCancelledCommands() throws Exception {

        command.cancel();
        sut.write(context, Collections.singleton(command), promise);

        verifyNoInteractions(context);
        assertThat(stack).isEmpty();

        verify(promise).trySuccess();
    }

    @Test
    void shouldCancelCommandOnQueueSingleFailure() throws Exception {

        Command<String, String, String> commandMock = mock(Command.class);

        RuntimeException exception = new RuntimeException();
        when(commandMock.getOutput()).thenThrow(exception);

        ChannelPromise channelPromise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
        try {
            sut.write(context, commandMock, channelPromise);
            fail("Missing RuntimeException");
        } catch (RuntimeException e) {
            assertThat(e).isSameAs(exception);
        }

        assertThat(stack).isEmpty();
        verify(commandMock).completeExceptionally(exception);
    }

    @Test
    void shouldCancelCommandOnQueueBatchFailure() throws Exception {

        Command<String, String, String> commandMock = mock(Command.class);

        RuntimeException exception = new RuntimeException();
        when(commandMock.getOutput()).thenThrow(exception);

        ChannelPromise channelPromise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
        try {
            sut.write(context, Arrays.asList(commandMock), channelPromise);
            fail("Missing RuntimeException");
        } catch (RuntimeException e) {
            assertThat(e).isSameAs(exception);
        }

        assertThat(stack).isEmpty();
        verify(commandMock).completeExceptionally(exception);
    }

    @Test
    void shouldFailOnDuplicateCommands() throws Exception {

        Command<String, String, String> commandMock = mock(Command.class);

        ChannelPromise channelPromise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
        sut.write(context, Arrays.asList(commandMock, commandMock), channelPromise);

        assertThat(stack).isEmpty();
        verify(commandMock).completeExceptionally(any(RedisException.class));
    }

    @Test
    void shouldWriteActiveCommands() throws Exception {

        when(promise.isVoid()).thenReturn(true);

        sut.write(context, command, promise);

        verify(context).write(command, promise);
        assertThat(stack).hasSize(1).allMatch(o -> o instanceof LatencyMeteredCommand);
    }

    @Test
    void shouldConsiderQueueLimits() throws Exception {

        sut = new CommandHandler(ClientOptions.builder().requestQueueSize(1).build(), clientResources, endpoint);
        stack = (Queue) ReflectionTestUtils.getField(sut, "stack");

        when(promise.isVoid()).thenReturn(true);

        Command<String, String, String> command1 = new Command<>(CommandType.APPEND, new StatusOutput<>(StringCodec.UTF8),
                null);

        Command<String, String, String> command2 = new Command<>(CommandType.APPEND, new StatusOutput<>(StringCodec.UTF8),
                null);

        sut.write(context, command1, promise);
        assertThatThrownBy(() -> sut.write(context, command2, promise)).isInstanceOf(RedisException.class);

        verify(context).write(command1, promise);
        verify(context, never()).write(command2, promise);
    }

    @Test
    void shouldConsiderMaxQueueLimits() throws Exception {

        sut = new CommandHandler(ClientOptions.builder().requestQueueSize(Integer.MAX_VALUE - 1).build(), clientResources,
                endpoint);
        stack = (Queue) ReflectionTestUtils.getField(sut, "stack");

        when(promise.isVoid()).thenReturn(true);

        Command<String, String, String> command1 = new Command<>(CommandType.APPEND, new StatusOutput<>(StringCodec.UTF8),
                null);

        Command<String, String, String> command2 = new Command<>(CommandType.APPEND, new StatusOutput<>(StringCodec.UTF8),
                null);

        sut.write(context, command1, promise);
        sut.write(context, command2, promise);

        verify(context).write(command1, promise);
        verify(context).write(command2, promise);
    }

    @Test
    void shouldNotWriteCancelledCommandBatch() throws Exception {

        command.cancel();
        sut.write(context, Arrays.asList(command), promise);

        verifyNoInteractions(context);
        assertThat((Collection) ReflectionTestUtils.getField(sut, "stack")).isEmpty();
    }

    @Test
    void shouldWriteSingleActiveCommandsInBatch() throws Exception {

        List<Command<String, String, String>> commands = Arrays.asList(command);
        when(promise.isVoid()).thenReturn(true);
        sut.write(context, commands, promise);

        verify(context).write(command, promise);
        assertThat(stack).hasSize(1);
    }

    @Test
    void shouldWriteActiveCommandsInBatch() throws Exception {

        Command<String, String, String> anotherCommand = new Command<>(CommandType.APPEND, new StatusOutput<>(StringCodec.UTF8),
                null);

        List<Command<String, String, String>> commands = Arrays.asList(command, anotherCommand);
        when(promise.isVoid()).thenReturn(true);
        sut.write(context, commands, promise);

        verify(context).write(any(Set.class), eq(promise));
        assertThat(stack).hasSize(2);
    }

    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteActiveCommandsInMixedBatch() throws Exception {

        Command<String, String, String> command2 = new Command<>(CommandType.APPEND, new StatusOutput<>(StringCodec.UTF8),
                null);
        command.cancel();
        when(promise.isVoid()).thenReturn(true);

        sut.write(context, Arrays.asList(command, command2), promise);

        ArgumentCaptor<Collection> captor = ArgumentCaptor.forClass(Collection.class);
        verify(context).write(captor.capture(), any());

        assertThat(captor.getValue()).containsOnly(command2);
        assertThat(stack).hasSize(1).allMatch(o -> o instanceof LatencyMeteredCommand)
                .allMatch(o -> CommandWrapper.unwrap((RedisCommand) o) == command2);
    }

    @Test
    void shouldRecordCorrectFirstResponseLatency() throws Exception {

        ChannelPromise channelPromise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
        channelPromise.setSuccess();

        sut.channelRegistered(context);
        sut.channelActive(context);

        sut.write(context, command, channelPromise);
        Delay.delay(Duration.ofMillis(10));

        sut.channelRead(context, Unpooled.wrappedBuffer("*1\r\n+OK\r\n".getBytes()));

        verify(latencyCollector).recordCommandLatency(any(), any(), any(LatencyMeteredCommand.class), gt(0L), gt(0L));

        sut.channelUnregistered(context);
    }

    @Test
    void shouldIgnoreNonReadableBuffers() throws Exception {

        ByteBuf byteBufMock = mock(ByteBuf.class);
        when(byteBufMock.isReadable()).thenReturn(false);

        sut.channelRead(context, byteBufMock);

        verify(byteBufMock, never()).release();
    }

    @Test
    void shouldNotifyPushListener() throws Exception {

        ChannelPromise channelPromise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
        channelPromise.setSuccess();

        sut.channelRegistered(context);
        sut.channelActive(context);

        sut.channelRead(context, Unpooled.wrappedBuffer(">2\r\n+caching\r\n+foo\r\n".getBytes()));

        ArgumentCaptor<PushMessage> messageCaptor = ArgumentCaptor.forClass(PushMessage.class);
        verify(listener).onPushMessage(messageCaptor.capture());

        PushMessage message = messageCaptor.getValue();
        assertThat(message.getType()).isEqualTo("caching");
        assertThat(message.getContent()).containsExactly(ByteBuffer.wrap("caching".getBytes()),
                ByteBuffer.wrap("foo".getBytes()));
    }

    @Test
    void shouldNotDiscardReadBytes() throws Exception {

        ChannelPromise channelPromise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
        channelPromise.setSuccess();

        sut.channelRegistered(context);
        sut.channelActive(context);

        sut.getStack().add(new Command<>(CommandType.PING, new StatusOutput<>(StringCodec.UTF8)));

        // set the command handler buffer capacity to 30, make it easy to test
        ByteBuf internalBuffer = context.alloc().buffer(30);
        sut.setReadBuffer(internalBuffer);

        // mock a multi reply, which will reach the buffer usage ratio
        ByteBuf msg = context.alloc().buffer(100);

        msg.writeBytes("*1\r\n+OK\r\n".getBytes());

        sut.channelRead(context, msg);

        assertThat(internalBuffer.readerIndex()).isEqualTo(9);
        assertThat(internalBuffer.writerIndex()).isEqualTo(9);
        sut.channelUnregistered(context);
    }

    @Test
    void shouldDiscardReadBytes() throws Exception {

        ChannelPromise channelPromise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
        channelPromise.setSuccess();

        sut.channelRegistered(context);
        sut.channelActive(context);

        sut.getStack().add(new Command<>(CommandType.PING, new StatusOutput<>(StringCodec.UTF8)));
        sut.getStack().add(new Command<>(CommandType.PING, new StatusOutput<>(StringCodec.UTF8)));
        sut.getStack().add(new Command<>(CommandType.PING, new StatusOutput<>(StringCodec.UTF8)));

        // set the command handler buffer capacity to 30, make it easy to test
        ByteBuf internalBuffer = context.alloc().buffer(30);
        sut.setReadBuffer(internalBuffer);

        // mock a multi reply, which will reach the buffer usage ratio
        ByteBuf msg = context.alloc().buffer(100);

        msg.writeBytes("*1\r\n+OK\r\n".getBytes());
        msg.writeBytes("*1\r\n+OK\r\n".getBytes());
        msg.writeBytes("*1\r\n+OK\r\n".getBytes());

        sut.channelRead(context, msg);

        assertThat(internalBuffer.readerIndex()).isEqualTo(0);
        assertThat(internalBuffer.writerIndex()).isEqualTo(0);
        sut.channelUnregistered(context);
    }

    @Test
    void shouldCallPolicyToDiscardReadBytes() throws Exception {

        DecodeBufferPolicy policy = mock(DecodeBufferPolicy.class);

        CommandHandler commandHandler = new CommandHandler(ClientOptions.builder().decodeBufferPolicy(policy).build(),
                clientResources, endpoint);

        ChannelPromise channelPromise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
        channelPromise.setSuccess();

        commandHandler.channelRegistered(context);
        commandHandler.channelActive(context);

        commandHandler.getStack().add(new Command<>(CommandType.PING, new StatusOutput<>(StringCodec.UTF8)));

        ByteBuf msg = context.alloc().buffer(100);
        msg.writeBytes("*1\r\n+OK\r\n".getBytes());

        commandHandler.channelRead(context, msg);
        commandHandler.channelUnregistered(context);

        verify(policy).afterCommandDecoded(any());
    }

    @Test
    void shouldHandleIncompleteResponses() throws Exception {

        Command<String, String, List<String>> lrangeCommand = new Command<>(CommandType.LRANGE,
                new ValueListOutput<>(StringCodec.UTF8), new CommandArgs<>(StringCodec.UTF8).addKey("lrangeKey").add(0).add(1));

        Command<String, String, List<KeyValue<String, String>>> hmgetCommand = new Command<>(CommandType.HMGET,
                new KeyValueListOutput<>(StringCodec.UTF8, Arrays.asList("KEY1", "KEY2", "KEY3")),
                new CommandArgs<>(StringCodec.UTF8).addKeys("hmgetKey", "KEY1", "KEY2", "KEY3"));

        ChannelPromise channelPromise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
        channelPromise.setSuccess();

        sut.channelRegistered(context);
        sut.channelActive(context);

        sut.write(context, lrangeCommand, channelPromise);
        assertThat(stack).hasSize(1);

        // the LRANGE response comes back across two channelReads
        sut.channelRead(context, Unpooled.wrappedBuffer(("*4\r\n" + "$3\r\nONE\r\n" + "$4\r\n>TW").getBytes()));
        assertThat(stack).hasSize(1);

        sut.channelRead(context, Unpooled.wrappedBuffer(("O\r\n" + "$5\r\nTHREE\r\n" + "$4\r\nFOUR\r\n").getBytes()));
        assertThat(stack).isEmpty();
        assertThat(lrangeCommand.get()).isNotNull();
        assertThat(lrangeCommand.get()).hasSize(4);

        sut.write(context, hmgetCommand, channelPromise);

        // the HMGET response comes back in another read
        sut.channelRead(context, Unpooled.wrappedBuffer("*3\r\n$4\r\nVAL1\r\n$4\r\nVAL2\r\n$4\r\nVAL3\r\n".getBytes()));

        assertThat(stack.isEmpty()).isTrue();
        assertThat(hmgetCommand.get()).isNotNull();
        assertThat(hmgetCommand.get()).hasSize(3);
    }

    /**
     * @see <a href="https://github.com/redis/lettuce/issues/3087">Issue 3087</a>
     */
    @Test
    void shouldHandleNullBuffers() throws Exception {
        sut.setReadBuffer(null);
        sut.channelRead(context, Unpooled.wrappedBuffer(("*4\r\n" + "$3\r\nONE\r\n" + "$4\r\n>TW").getBytes()));
        assertThat(stack).hasSize(0);

        sut.channelUnregistered(context);
    }

    /**
     * @see <a href="https://github.com/redis/lettuce/issues/4083">Issue 4083</a>
     */
    @ParameterizedTest
    @ValueSource(strings = { "*2", "%1" })
    void shouldCompleteHgetallWhenFieldAndValueArriveInSeparateReads(String header) throws Exception {

        AsyncCommand<String, String, Map<String, String>> hgetall = new AsyncCommand<>(new Command<>(CommandType.HGETALL,
                new MapOutput<>(StringCodec.UTF8), new CommandArgs<>(StringCodec.UTF8).addKey("hash")));
        connectAndWrite(hgetall);

        sut.channelRead(context, Unpooled.copiedBuffer(header + "\r\n$5\r\ncolor\r\n", StandardCharsets.US_ASCII));
        assertThat(hgetall).isNotDone();

        sut.channelRead(context, Unpooled.copiedBuffer("$3\r\nred\r\n", StandardCharsets.US_ASCII));
        assertThat(hgetall).isCompletedWithValue(Collections.singletonMap("color", "red"));
        assertThat(disconnectAndDrain()).isEmpty();
    }

    /**
     * @see <a href="https://github.com/redis/lettuce/issues/4083">Issue 4083</a>
     */
    @ParameterizedTest
    @ValueSource(strings = { "*2\r\n", "*2\r\n$5\r\ncolor\r\n" })
    void shouldFailPartiallyDecodedCommandOnDisconnectAndDrainRemainingCommands(String reply) throws Exception {

        AsyncCommand<String, String, Map<String, String>> hgetall = new AsyncCommand<>(new Command<>(CommandType.HGETALL,
                new MapOutput<>(StringCodec.UTF8), new CommandArgs<>(StringCodec.UTF8).addKey("hash")));
        AsyncCommand<String, String, String> get = new AsyncCommand<>(new Command<>(CommandType.GET,
                new ValueOutput<>(StringCodec.UTF8), new CommandArgs<>(StringCodec.UTF8).addKey("k")));

        connectAndWrite(hgetall, get);
        assertThat(stack).hasSize(2);

        sut.channelRead(context, Unpooled.wrappedBuffer(reply.getBytes()));
        assertThat(hgetall.isDone()).isFalse();

        Collection<RedisCommand<?, ?, ?>> drained = disconnectAndDrain();

        assertThat(hgetall.isCompletedExceptionally()).isTrue();
        assertThatThrownBy(hgetall::join).hasCauseInstanceOf(RedisConnectionException.class);
        assertThat(get.isDone()).isFalse();
        assertThat(drained).containsExactly(get);
    }

    /**
     * @see <a href="https://github.com/redis/lettuce/issues/4083">Issue 4083</a>
     */
    @ParameterizedTest
    @ValueSource(strings = { "*2", "%1" })
    void shouldFailReactiveHgetallWithoutEmittingAPartialResult(String header,
            @Mock StatefulRedisConnection<String, String> connection) throws Exception {

        when(connection.getResources()).thenReturn(clientResources);
        when(connection.getOptions()).thenReturn(ClientOptions.create());
        when(connection.dispatch(any(RedisCommand.class))).thenAnswer(invocation -> {
            RedisCommand<?, ?, ?> command = invocation.getArgument(0);
            connectAndWrite(command);
            return command;
        });

        RedisReactiveCommandsImpl<String, String> reactive = new RedisReactiveCommandsImpl<>(connection, StringCodec.UTF8);
        StepVerifier subscriber = StepVerifier.create(reactive.hgetall("hash")).expectError(RedisConnectionException.class)
                .verifyLater();

        sut.channelRead(context, Unpooled.copiedBuffer(header + "\r\n$5\r\ncolor\r\n", StandardCharsets.US_ASCII));

        assertThat(disconnectAndDrain()).isEmpty();
        subscriber.verify(Duration.ofSeconds(1));
    }

    @Test
    void shouldKeepPendingCommandWhenDisconnectingDuringAnInterleavedPubSubMessage() throws Exception {

        ClientOptions options = ClientOptions.create();
        PubSubEndpoint<String, String> pubSubEndpoint = new PubSubEndpoint<>(options, clientResources);
        pubSubEndpoint.setConnectionFacade(mock(ConnectionFacade.class));
        sut = new PubSubCommandHandler<>(options, clientResources, StringCodec.UTF8, pubSubEndpoint);
        Command<String, String, String> ping = new Command<>(CommandType.PING, new StatusOutput<>(StringCodec.UTF8));

        connectAndWrite(ping);
        sut.channelRead(context, Unpooled.copiedBuffer("*3\r\n$7\r\nmessage\r\n", StandardCharsets.US_ASCII));
        sut.channelInactive(context);

        assertThat(ping.isDone()).isFalse();
        assertThat(pubSubEndpoint.drainCommands()).containsExactly(ping);
        sut.channelUnregistered(context);
    }

    @ParameterizedTest
    @ValueSource(strings = { ">2\r\n+caching\r\n", "$5\r\nhel" })
    void shouldDrainGetWhenPartialPushOrBulkStringLeavesOutputUntouched(String reply) throws Exception {

        AsyncCommand<String, String, String> get = new AsyncCommand<>(new Command<>(CommandType.GET,
                new ValueOutput<>(StringCodec.UTF8), new CommandArgs<>(StringCodec.UTF8).addKey("k")));

        connectAndWrite(get);
        sut.channelRead(context, Unpooled.copiedBuffer(reply, StandardCharsets.US_ASCII));

        Collection<RedisCommand<?, ?, ?>> drained = disconnectAndDrain();

        assertThat(get).isNotDone();
        assertThat(drained).containsExactly(get);
    }

    /**
     * @see <a href="https://github.com/redis/lettuce/issues/4083">Issue 4083</a>
     */
    @Test
    void shouldDrainTransactionWhenDisconnectOccursDuringPartialMultiReply() throws Exception {

        AsyncCommand<String, String, String> multi = new AsyncCommand<>(
                new Command<>(CommandType.MULTI, new StatusOutput<>(StringCodec.UTF8)));
        TransactionalCommand<String, String, String> set = new TransactionalCommand<>(
                new AsyncCommand<>(new Command<>(CommandType.SET, new StatusOutput<>(StringCodec.UTF8),
                        new CommandArgs<>(StringCodec.UTF8).addKey("k").addValue("v"))));
        MultiOutput<String, String> multiOutput = new MultiOutput<>(StringCodec.UTF8);
        multiOutput.add(set);
        AsyncCommand<String, String, TransactionResult> exec = new AsyncCommand<>(new Command<>(CommandType.EXEC, multiOutput));

        connectAndWrite(multi, set, exec);

        // Partial simple string reply for MULTI must not fail MULTI and leak SET outside the transaction.
        sut.channelRead(context, Unpooled.wrappedBuffer("+O".getBytes()));

        Collection<RedisCommand<?, ?, ?>> drained = disconnectAndDrain();

        assertThat(multi.isDone()).isFalse();
        assertThat(set.isDone()).isFalse();
        assertThat(exec.isDone()).isFalse();
        assertThat(drained).containsExactly(multi, set, exec);
    }

    /**
     * @see <a href="https://github.com/redis/lettuce/issues/4083">Issue 4083</a>
     */
    @Test
    void shouldFailRemainingTransactionCommandsWhenExecDisconnectsMidReply() throws Exception {

        AsyncCommand<String, String, String> set1 = new AsyncCommand<>(new Command<>(CommandType.SET,
                new StatusOutput<>(StringCodec.UTF8), new CommandArgs<>(StringCodec.UTF8).addKey("k1").addValue("v1")));
        AsyncCommand<String, String, String> set2 = new AsyncCommand<>(new Command<>(CommandType.SET,
                new StatusOutput<>(StringCodec.UTF8), new CommandArgs<>(StringCodec.UTF8).addKey("k2").addValue("v2")));
        TransactionalCommand<String, String, String> txSet1 = new TransactionalCommand<>(set1);
        TransactionalCommand<String, String, String> txSet2 = new TransactionalCommand<>(set2);

        // Simulate submission completion (+QUEUED) so only EXEC completion remains.
        txSet1.complete();
        txSet2.complete();

        MultiOutput<String, String> multiOutput = new MultiOutput<>(StringCodec.UTF8);
        multiOutput.add(txSet1);
        multiOutput.add(txSet2);
        AsyncCommand<String, String, TransactionResult> exec = new AsyncCommand<>(new Command<>(CommandType.EXEC, multiOutput));

        connectAndWrite(exec);

        // Partial EXEC array reply with only the first inner command's reply before disconnect.
        sut.channelRead(context, Unpooled.wrappedBuffer("*2\r\n+OK\r\n".getBytes()));
        assertThat(set1.isDone()).isTrue();
        assertThat(set1.join()).isEqualTo("OK");
        assertThat(set2.isDone()).isFalse();
        assertThat(exec.isDone()).isFalse();

        Collection<RedisCommand<?, ?, ?>> drained = disconnectAndDrain();

        assertThat(exec.isCompletedExceptionally()).isTrue();
        assertThatThrownBy(exec::join).hasCauseInstanceOf(RedisConnectionException.class);
        assertThat(set2.isCompletedExceptionally()).isTrue();
        assertThatThrownBy(set2::join).hasCauseInstanceOf(RedisConnectionException.class);
        assertThat(drained).isEmpty();
    }

    /**
     * @see <a href="https://github.com/redis/lettuce/issues/4083">Issue 4083</a>
     */
    @Test
    void shouldFailPendingTransactionCommandsWhenConnectionResetFailsExecBeforeDisconnect() throws Exception {

        AsyncCommand<String, String, Map<String, String>> hgetall = new AsyncCommand<>(
                new Command<>(CommandType.HGETALL, new MapOutput<>(StringCodec.UTF8)));
        TransactionalCommand<String, String, Map<String, String>> queued = new TransactionalCommand<>(hgetall);
        MultiOutput<String, String> output = new MultiOutput<>(StringCodec.UTF8);
        output.add(queued);
        AsyncCommand<String, String, TransactionResult> exec = new AsyncCommand<>(new Command<>(CommandType.EXEC, output));
        AsyncCommand<String, String, String> get = new AsyncCommand<>(
                new Command<>(CommandType.GET, new ValueOutput<>(StringCodec.UTF8)));

        connectAndWrite(queued, exec, get);
        sut.channelRead(context, Unpooled.wrappedBuffer("+QUEUED\r\n*1\r\n*2\r\n$5\r\ncolor\r\n".getBytes()));
        IOException reset = new IOException("Connection reset");
        sut.exceptionCaught(context, reset);
        assertThat(exec.isCompletedExceptionally()).isTrue();

        Collection<RedisCommand<?, ?, ?>> drained = disconnectAndDrain();

        assertThatThrownBy(exec::join).hasCause(reset);
        assertThat(hgetall.isCompletedExceptionally()).isTrue();
        assertThatThrownBy(hgetall::join).hasCauseInstanceOf(RedisConnectionException.class);
        assertThat(get.isDone()).isFalse();
        assertThat(drained).containsExactly(get);
    }

    @Test
    void shouldStillDrainRemainingCommandsWhenFailingPartiallyDecodedCommandThrows() throws Exception {

        CommandWrapper<String, String, Map<String, String>> failingHgetall = new CommandWrapper<String, String, Map<String, String>>(
                new Command<>(CommandType.HGETALL, new MapOutput<>(StringCodec.UTF8),
                        new CommandArgs<>(StringCodec.UTF8).addKey("hash"))) {

            @Override
            public boolean completeExceptionally(Throwable ex) {
                throw new IllegalStateException("subscriber failure");
            }

        };
        AsyncCommand<String, String, String> get = new AsyncCommand<>(new Command<>(CommandType.GET,
                new ValueOutput<>(StringCodec.UTF8), new CommandArgs<>(StringCodec.UTF8).addKey("k")));

        connectAndWrite(failingHgetall, get);

        sut.channelRead(context, Unpooled.wrappedBuffer("*2\r\n$5\r\ncolor\r\n".getBytes()));

        Collection<RedisCommand<?, ?, ?>> drained = disconnectAndDrain();

        assertThat(get.isDone()).isFalse();
        assertThat(drained).containsExactly(get);
    }

    private void connectAndWrite(RedisCommand<?, ?, ?>... commands) throws Exception {

        sut.channelRegistered(context);
        sut.channelActive(context);

        for (RedisCommand<?, ?, ?> command : commands) {
            ChannelPromise promise = new DefaultChannelPromise(channel, ImmediateEventExecutor.INSTANCE);
            sut.write(context, command, promise.setSuccess());
        }
    }

    private Collection<RedisCommand<?, ?, ?>> disconnectAndDrain() throws Exception {

        List<RedisCommand<?, ?, ?>> drained = new ArrayList<>();
        doAnswer(invocation -> {
            HasQueuedCommands queued = invocation.getArgument(0);
            drained.addAll(queued.drainQueue());
            return null;
        }).when(endpoint).notifyDrainQueuedCommands(any());

        sut.channelInactive(context);
        verify(endpoint).notifyDrainQueuedCommands(sut);
        sut.channelUnregistered(context);
        return drained;
    }

}
