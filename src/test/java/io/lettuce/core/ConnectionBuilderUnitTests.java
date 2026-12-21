package io.lettuce.core;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import io.lettuce.core.protocol.RedisHandshakeHandler;
import io.lettuce.core.resource.ClientResources;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.Timeout;
import io.netty.util.Timer;
import io.netty.util.TimerTask;
import io.netty.util.concurrent.ImmediateEventExecutor;

@Tag(UNIT_TEST)
class ConnectionBuilderUnitTests {

    @Test
    void shouldUseIndependentInitializationTimeout() throws Exception {
        ClientOptions options = ClientOptions.builder().connectionInitializationTimeout(Duration.ofSeconds(10)).build();

        assertInitializationTimeout(options, Duration.ofSeconds(1), Duration.ofSeconds(10));
    }

    @Test
    void shouldAllowShorterInitializationTimeout() throws Exception {
        ClientOptions options = ClientOptions.builder().connectionInitializationTimeout(Duration.ofSeconds(1)).build();

        assertInitializationTimeout(options, Duration.ofSeconds(10), Duration.ofSeconds(1));
    }

    @Test
    void shouldDefaultToUriTimeoutEvenWithFixedCommandTimeout() throws Exception {
        ClientOptions options = ClientOptions.builder().timeoutOptions(TimeoutOptions.enabled(Duration.ofSeconds(1))).build();

        assertInitializationTimeout(options, Duration.ofSeconds(5), Duration.ofSeconds(5));
    }

    @Test
    void shouldResolveUriTimeoutPerConnectionAfterReset() throws Exception {

        ClientOptions options = ClientOptions.builder().connectionInitializationTimeout(Duration.ofSeconds(1)).build().mutate()
                .connectionInitializationTimeout(null).build();

        assertInitializationTimeout(options, Duration.ofMillis(250), Duration.ofMillis(250));
        assertInitializationTimeout(options, Duration.ofSeconds(2), Duration.ofSeconds(2));
    }

    private void assertInitializationTimeout(ClientOptions options, Duration uriTimeout, Duration expected) throws Exception {

        ClientResources resources = mock(ClientResources.class);
        Timer timer = mock(Timer.class);
        Timeout timeout = mock(Timeout.class);
        when(timer.newTimeout(any(), anyLong(), any())).thenReturn(timeout);
        when(resources.timer()).thenReturn(timer);
        when(resources.eventExecutorGroup()).thenReturn(ImmediateEventExecutor.INSTANCE);
        ConnectionBuilder builder = ConnectionBuilder.connectionBuilder().clientOptions(options).clientResources(resources)
                .connectionInitializer(channel -> new CompletableFuture<>()).bootstrap(new Bootstrap());
        builder.apply(RedisURI.Builder.redis("localhost").withTimeout(uriTimeout).build());

        EmbeddedChannel channel = new EmbeddedChannel(builder.getHandshakeHandler());
        try {
            assertThat(builder.getTimeout()).isEqualTo(uriTimeout);
            ArgumentCaptor<TimerTask> task = ArgumentCaptor.forClass(TimerTask.class);
            verify(timer).newTimeout(task.capture(), eq(expected.toNanos()), eq(TimeUnit.NANOSECONDS));

            RedisHandshakeHandler handler = channel.pipeline().get(RedisHandshakeHandler.class);
            CompletableFuture<Void> initialized = handler.channelInitialized().toCompletableFuture();
            assertThat(initialized).isNotDone();
            task.getValue().run(timeout);
            assertThat(channel.isOpen()).isFalse();
            assertThat(initialized).isCompletedExceptionally();
            assertThatThrownBy(initialized::join).hasCauseInstanceOf(RedisCommandTimeoutException.class);
        } finally {
            channel.finishAndReleaseAll();
        }
    }

}
