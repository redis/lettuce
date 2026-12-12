package io.lettuce.core.masterreplica;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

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

import io.lettuce.core.RedisURI;
import io.lettuce.core.models.role.RedisInstance;
import io.lettuce.core.models.role.RedisNodeDescription;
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
        sut.close();

        topology.complete(Collections.emptyList());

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
