package io.lettuce.core.masterreplica;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.models.role.RedisInstance;
import io.lettuce.core.models.role.RedisNodeDescription;
import io.lettuce.core.resource.DefaultClientResources;
import io.netty.util.concurrent.EventExecutorGroup;
import io.netty.util.concurrent.ScheduledFuture;

/**
 * Unit tests for {@link SentinelTopologyRefreshScheduler}.
 */
@Tag(UNIT_TEST)
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SentinelTopologyRefreshSchedulerUnitTests {

    private static final RedisURI SENTINEL_URI = RedisURI.create("localhost", 26379);

    private static final List<RedisNodeDescription> NODES = Collections.singletonList(
            new RedisMasterReplicaNode("localhost", 6379, RedisURI.create("localhost", 6379), RedisInstance.Role.UPSTREAM));

    @Mock
    private MasterReplicaTopologyRefresh refresh;

    @Mock
    private MasterReplicaConnectionProvider<String, String> connectionProvider;

    @Mock
    private EventExecutorGroup eventExecutors;

    @Mock
    private ScheduledFuture<?> retryFuture;

    private SentinelTopologyRefreshScheduler sut;

    @BeforeEach
    void before() {

        doReturn(retryFuture).when(eventExecutors).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));

        sut = new SentinelTopologyRefreshScheduler(refresh, connectionProvider, SENTINEL_URI, eventExecutors);
    }

    @Test
    void shouldCoalesceEventsDuringRefreshAndApplyNewUpstream() {

        List<RedisNodeDescription> promoted = Collections.singletonList(
                new RedisMasterReplicaNode("localhost", 6380, RedisURI.create("localhost", 6380), RedisInstance.Role.UPSTREAM));
        CompletableFuture<List<RedisNodeDescription>> first = new CompletableFuture<>();
        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(first).thenReturn(CompletableFuture.completedFuture(promoted));

        sut.run();
        sut.run();
        sut.run();
        verify(refresh).getNodesAsync(SENTINEL_URI);

        first.complete(NODES);

        verify(refresh, times(2)).getNodesAsync(SENTINEL_URI);
        verify(connectionProvider).setKnownNodes(promoted);
        verify(eventExecutors, never()).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldReplayEventAfterFailedRefresh() {

        CompletableFuture<List<RedisNodeDescription>> first = new CompletableFuture<>();
        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(first).thenReturn(CompletableFuture.completedFuture(NODES));

        sut.run();
        sut.run();
        first.completeExceptionally(new IllegalStateException("boom"));

        verify(connectionProvider).setKnownNodes(NODES);
        verify(eventExecutors, never()).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldKeepRetryingWhenTimerExpiresDuringAnEmptyRefresh() {

        CompletableFuture<List<RedisNodeDescription>> second = new CompletableFuture<>();
        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(Collections.emptyList()))
                .thenReturn(second).thenReturn(CompletableFuture.completedFuture(NODES));
        ArgumentCaptor<Runnable> retries = ArgumentCaptor.forClass(Runnable.class);

        sut.run();
        verify(eventExecutors).schedule(retries.capture(), anyLong(), any(TimeUnit.class));
        sut.run();
        retries.getValue().run();
        verify(refresh, times(2)).getNodesAsync(SENTINEL_URI);

        second.complete(Collections.emptyList());

        verify(eventExecutors, times(2)).schedule(retries.capture(), anyLong(), any(TimeUnit.class));
        retries.getValue().run();
        verify(connectionProvider).setKnownNodes(NODES);
    }

    @Test
    void shouldIgnoreCancelledRetryEvenAfterAnotherRetryIsScheduled() {

        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(Collections.emptyList()))
                .thenReturn(CompletableFuture.completedFuture(NODES))
                .thenReturn(CompletableFuture.completedFuture(Collections.emptyList()));

        sut.run();
        sut.run();
        sut.run();

        ArgumentCaptor<Runnable> retries = ArgumentCaptor.forClass(Runnable.class);
        verify(eventExecutors, times(2)).schedule(retries.capture(), anyLong(), any(TimeUnit.class));
        retries.getAllValues().get(0).run();
        verify(refresh, times(3)).getNodesAsync(SENTINEL_URI);

        retries.getValue().run();
        verify(refresh, times(4)).getNodesAsync(SENTINEL_URI);
    }

    @Test
    void shouldCancelRetryOnClientShutdownWithSharedResources() {

        DefaultClientResources resources = DefaultClientResources.create();
        RedisClient client = RedisClient.create(resources);
        try {
            SentinelConnector<String, String> connector = new SentinelConnector<>(client, StringCodec.UTF8, SENTINEL_URI);
            SentinelTopologyRefresh listener = new SentinelTopologyRefresh(client, "master", Collections.emptyList());
            when(connectionProvider.closeAsync()).thenReturn(CompletableFuture.completedFuture(null));
            when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(Collections.emptyList()));
            StatefulRedisMasterReplicaConnection<String, String> connection = connector
                    .initializeConnection(listener, connectionProvider, sut, NODES).toCompletableFuture().join();

            sut.run();
            client.shutdown();

            assertThat(resources.eventExecutorGroup().isShuttingDown()).isFalse();
            assertThat(connection.isOpen()).isFalse();
            verify(retryFuture).cancel(false);
            sut.run();
            verify(refresh).getNodesAsync(SENTINEL_URI);
        } finally {
            client.shutdown();
            resources.shutdown(0, 2, TimeUnit.SECONDS).syncUninterruptibly();
        }
    }

    @Test
    void shouldCloseConnectionWhenClientShutsDownDuringBind() {

        DefaultClientResources resources = DefaultClientResources.create();
        RedisClient client = RedisClient.create(resources);
        try {
            SentinelConnector<String, String> connector = new SentinelConnector<>(client, StringCodec.UTF8, SENTINEL_URI);
            SentinelTopologyRefresh listener = mock(SentinelTopologyRefresh.class);
            CompletableFuture<Void> bind = new CompletableFuture<>();
            when(listener.bind(sut)).thenReturn(bind);
            when(listener.closeAsync()).thenReturn(CompletableFuture.completedFuture(null));
            when(connectionProvider.closeAsync()).thenReturn(CompletableFuture.completedFuture(null));

            CompletableFuture<StatefulRedisMasterReplicaConnection<String, String>> connection = connector
                    .initializeConnection(listener, connectionProvider, sut, NODES).toCompletableFuture();
            client.shutdown();
            bind.complete(null);

            assertThatThrownBy(connection::join).hasCauseInstanceOf(IllegalStateException.class);
            verify(listener).closeAsync();
            verify(connectionProvider).closeAsync();
            sut.run();
            verify(refresh, never()).getNodesAsync(SENTINEL_URI);
        } finally {
            client.shutdown();
            resources.shutdown(0, 2, TimeUnit.SECONDS).syncUninterruptibly();
        }
    }

    @Test
    void shouldScheduleRetryAfterEmptyTopologyAndStopAfterSuccessfulRetry() {

        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(Collections.emptyList()))
                .thenReturn(CompletableFuture.completedFuture(NODES));

        sut.run();

        verify(connectionProvider).setKnownNodes(Collections.emptyList());

        ArgumentCaptor<Runnable> retryCaptor = ArgumentCaptor.forClass(Runnable.class);
        verify(eventExecutors).schedule(retryCaptor.capture(), eq(SentinelTopologyRefreshScheduler.RETRY_DELAY.toMillis()),
                eq(TimeUnit.MILLISECONDS));

        retryCaptor.getValue().run();

        verify(connectionProvider).setKnownNodes(NODES);
        verify(refresh, times(2)).getNodesAsync(SENTINEL_URI);
        verify(eventExecutors, times(1)).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldNotScheduleMultipleRetriesForConsecutiveEmptyTopologies() {

        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(Collections.emptyList()));

        sut.run();
        sut.run();
        sut.run();

        verify(connectionProvider, times(3)).setKnownNodes(Collections.emptyList());
        verify(eventExecutors, times(1)).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldScheduleAnotherRetryWhenRetryReturnsEmptyTopology() {

        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(Collections.emptyList()));

        sut.run();

        ArgumentCaptor<Runnable> retryCaptor = ArgumentCaptor.forClass(Runnable.class);
        verify(eventExecutors).schedule(retryCaptor.capture(), anyLong(), any(TimeUnit.class));

        retryCaptor.getValue().run();

        verify(refresh, times(2)).getNodesAsync(SENTINEL_URI);
        verify(eventExecutors, times(2)).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldCancelPendingRetryOnClose() {

        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(Collections.emptyList()));

        sut.run();

        ArgumentCaptor<Runnable> retryCaptor = ArgumentCaptor.forClass(Runnable.class);
        verify(eventExecutors).schedule(retryCaptor.capture(), anyLong(), any(TimeUnit.class));

        sut.close();

        verify(retryFuture).cancel(false);

        retryCaptor.getValue().run();

        verify(refresh, times(1)).getNodesAsync(SENTINEL_URI);
        verify(eventExecutors, times(1)).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldNotApplyTopologyOrScheduleRetryWhenRefreshCompletesAfterClose() {

        CompletableFuture<List<RedisNodeDescription>> topology = new CompletableFuture<>();
        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(topology);

        sut.run();
        sut.run();
        sut.close();

        topology.complete(Collections.emptyList());

        verify(refresh).getNodesAsync(SENTINEL_URI);
        verify(connectionProvider, never()).setKnownNodes(anyCollection());
        verify(eventExecutors, never()).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldNotScheduleRetryWhenRefreshFailsAfterClose() {

        CompletableFuture<List<RedisNodeDescription>> topology = new CompletableFuture<>();
        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(topology);

        sut.run();
        sut.close();

        topology.completeExceptionally(new IllegalStateException("boom"));

        verify(connectionProvider, never()).setKnownNodes(anyCollection());
        verify(eventExecutors, never()).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldNotScheduleRetryWhenTopologyContainsNodes() {

        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(NODES));

        sut.run();

        verify(connectionProvider).setKnownNodes(NODES);
        verify(eventExecutors, never()).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldCancelPendingRetryWhenTopologyRefreshReturnsNodes() {

        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(Collections.emptyList()))
                .thenReturn(CompletableFuture.completedFuture(NODES));

        sut.run();
        sut.run();

        verify(retryFuture).cancel(false);
        verify(connectionProvider).setKnownNodes(NODES);
        verify(eventExecutors, times(1)).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldScheduleRetryWhenTopologyRefreshFails() {

        CompletableFuture<List<RedisNodeDescription>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new IllegalStateException("boom"));

        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(failed);

        sut.run();

        verify(connectionProvider, never()).setKnownNodes(anyCollection());
        verify(eventExecutors).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldNotScheduleRetryWhenEventExecutorIsShuttingDown() {

        when(eventExecutors.isShuttingDown()).thenReturn(true);
        when(refresh.getNodesAsync(SENTINEL_URI)).thenReturn(CompletableFuture.completedFuture(Collections.emptyList()));

        sut.run();

        verify(eventExecutors, never()).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void shouldNotRefreshAfterClose() {

        sut.close();
        sut.run();

        verify(refresh, never()).getNodesAsync(any(RedisURI.class));
        verify(eventExecutors, never()).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

}
