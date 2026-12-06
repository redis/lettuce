package io.lettuce.core.failover;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import io.lettuce.core.failover.health.HealthStatusListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.testcontainers.shaded.org.awaitility.Durations;

import io.lettuce.core.RedisConnectionStateListener;
import io.lettuce.core.RedisURI;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.reactive.RedisReactiveCommands;
import io.lettuce.core.api.push.PushListener;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.failover.api.CircuitBreakerStateChangeEvent;
import io.lettuce.core.failover.api.CircuitBreakerStateListener;
import io.lettuce.core.failover.api.DatabaseConfig;
import io.lettuce.core.failover.api.MultiDbOptions;
import io.lettuce.core.event.Event;
import io.lettuce.core.event.EventBus;
import io.lettuce.core.failover.event.AllDatabasesUnhealthyEvent;
import io.lettuce.core.failover.event.DatabaseSwitchEvent;
import io.lettuce.core.failover.event.SwitchReason;
import io.lettuce.core.failover.health.HealthCheck;
import io.lettuce.core.failover.health.HealthStatus;
import io.lettuce.core.failover.health.HealthStatusChangeEvent;
import io.lettuce.core.failover.health.HealthStatusManager;
import io.lettuce.core.protocol.RedisCommand;
import io.lettuce.core.resource.ClientResources;
import io.lettuce.core.tracing.Tracing;
import io.netty.util.concurrent.EventExecutorGroup;
import io.netty.util.concurrent.ScheduledFuture;

/**
 * Unit tests for {@link StatefulRedisMultiDbConnectionImpl}.
 *
 * @author Ali Takavci
 * @author Shin seongsu
 * @since 7.4
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@Tag(UNIT_TEST)
@DisplayName("StatefulRedisMultiDbConnectionImpl Unit Tests")
class StatefulRedisMultiDbConnectionImplUnitTests {

    @Mock
    private StatefulRedisConnection<String, String> connection1;

    @Mock
    private StatefulRedisConnection<String, String> connection2;

    @Mock
    private StatefulRedisConnection<String, String> connection3;

    @Mock
    private CircuitBreaker circuitBreaker1;

    @Mock
    private CircuitBreaker circuitBreaker2;

    @Mock
    private CircuitBreaker circuitBreaker3;

    @Mock
    private HealthCheck healthCheck1;

    @Mock
    private HealthCheck healthCheck2;

    @Mock
    private HealthCheck healthCheck3;

    @Mock
    private DatabaseEndpoint endpoint1;

    @Mock
    private DatabaseEndpoint endpoint2;

    @Mock
    private DatabaseEndpoint endpoint3;

    @Mock
    private ClientResources clientResources;

    @Mock
    private EventBus eventBus;

    @Mock
    private Tracing tracing;

    @Mock
    private HealthStatusManager healthStatusManager;

    @Mock
    private DatabaseFactory<StatefulRedisConnection<String, String>, String, String> connectionFactory;

    @Mock
    private EventExecutorGroup eventExecutorGroup;

    private RedisCodec<String, String> codec;

    private RedisURI uri1;

    private RedisURI uri2;

    private RedisURI uri3;

    private RedisDatabaseImpl<StatefulRedisConnection<String, String>> db1;

    private RedisDatabaseImpl<StatefulRedisConnection<String, String>> db2;

    private RedisDatabaseImpl<StatefulRedisConnection<String, String>> db3;

    private Map<RedisURI, RedisDatabaseImpl<StatefulRedisConnection<String, String>>> databases;

    @BeforeEach
    void setUp() {
        codec = StringCodec.UTF8;

        when(clientResources.tracing()).thenReturn(tracing);
        when(clientResources.eventBus()).thenReturn(eventBus);
        when(clientResources.eventExecutorGroup()).thenReturn(eventExecutorGroup);

        uri1 = RedisURI.create("redis://localhost:6379");
        uri2 = RedisURI.create("redis://localhost:6380");
        uri3 = RedisURI.create("redis://localhost:6381");

        // Setup circuit breakers
        when(circuitBreaker1.getCurrentState()).thenReturn(CircuitBreaker.State.CLOSED);
        when(circuitBreaker2.getCurrentState()).thenReturn(CircuitBreaker.State.CLOSED);
        when(circuitBreaker3.getCurrentState()).thenReturn(CircuitBreaker.State.CLOSED);

        // Setup health checks
        when(healthCheck1.getStatus()).thenReturn(HealthStatus.HEALTHY);
        when(healthCheck2.getStatus()).thenReturn(HealthStatus.HEALTHY);
        when(healthCheck3.getStatus()).thenReturn(HealthStatus.HEALTHY);

        // Setup connections
        when(connection1.isOpen()).thenReturn(true);
        when(connection2.isOpen()).thenReturn(true);
        when(connection3.isOpen()).thenReturn(true);
        when(connection1.closeAsync()).thenReturn(CompletableFuture.completedFuture(null));
        when(connection2.closeAsync()).thenReturn(CompletableFuture.completedFuture(null));
        when(connection3.closeAsync()).thenReturn(CompletableFuture.completedFuture(null));

        // Create database instances
        DatabaseConfig config1 = DatabaseConfig.builder(uri1).weight(1.0f).build();
        DatabaseConfig config2 = DatabaseConfig.builder(uri2).weight(0.5f).build();
        DatabaseConfig config3 = DatabaseConfig.builder(uri3).weight(0.25f).build();

        db1 = new RedisDatabaseImpl<>(config1, connection1, endpoint1, circuitBreaker1, healthCheck1);
        db2 = new RedisDatabaseImpl<>(config2, connection2, endpoint2, circuitBreaker2, healthCheck2);
        db3 = new RedisDatabaseImpl<>(config3, connection3, endpoint3, circuitBreaker3, healthCheck3);

        databases = new ConcurrentHashMap<>();
        databases.put(uri1, db1);
        databases.put(uri2, db2);
        databases.put(uri3, db3);
    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Constructor Tests")
    class ConstructorTests {

        @Test
        @DisplayName("Should throw IllegalArgumentException when connections is null")
        void shouldThrowWhenConnectionsIsNull() {
            assertThatThrownBy(() -> new StatefulRedisMultiDbConnectionImpl<>(null, null, clientResources, codec,
                    connectionFactory, healthStatusManager, null)).isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining("connections must not be empty");
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when connections is empty")
        void shouldThrowWhenConnectionsIsEmpty() {
            Map<RedisURI, RedisDatabaseImpl<StatefulRedisConnection<String, String>>> emptyMap = new HashMap<>();
            assertThatThrownBy(() -> new StatefulRedisMultiDbConnectionImpl<>(null, emptyMap, clientResources, codec,
                    connectionFactory, healthStatusManager, null)).isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining("connections must not be empty");
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when healthStatusManager is null")
        void shouldThrowWhenHealthStatusManagerIsNull() {
            assertThatThrownBy(() -> new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec,
                    connectionFactory, null, null)).isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining("healthStatusManager must not be null");
        }

        @Test
        @DisplayName("Should initialize with healthy database as current")
        void shouldInitializeWithHealthyDatabase() {
            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null)) {

                assertThat(connection.getCurrentDatabase()).isNotNull();
                assertThat(connection.getCurrentEndpoint()).isIn(uri1, uri2, uri3);

            }
        }

        @Test
        @DisplayName("Should register circuit breaker listeners for all databases")
        void shouldRegisterCircuitBreakerListeners() {
            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null)) {

                verify(circuitBreaker1).addListener(any());
                verify(circuitBreaker2).addListener(any());
                verify(circuitBreaker3).addListener(any());
            }
        }

        @Test
        @DisplayName("Should register health status listeners for all databases")
        void shouldRegisterHealthStatusListeners() {
            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null)) {

                verify(healthStatusManager).registerListener(eq(uri1), any());
                verify(healthStatusManager).registerListener(eq(uri2), any());
                verify(healthStatusManager).registerListener(eq(uri3), any());
            }
        }

        @Test
        @DisplayName("Should select database with highest weight when all are healthy")
        void shouldSelectHighestWeightDatabase() {
            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null)) {

                // db1 has weight 1.0, which is the highest
                assertThat(connection.getCurrentEndpoint()).isEqualTo(uri1);
            }
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Connection State Tests")
    class ConnectionStateTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);
        }

        @Test
        @DisplayName("Should return current endpoint")
        void shouldReturnCurrentEndpoint() {
            RedisURI currentEndpoint = connection.getCurrentEndpoint();
            assertThat(currentEndpoint).isNotNull();
            assertThat(currentEndpoint).isIn(uri1, uri2, uri3);
        }

        @Test
        @DisplayName("Should return all endpoints")
        void shouldReturnAllEndpoints() {
            Iterable<RedisURI> endpoints = connection.getEndpoints();
            assertThat(endpoints).containsExactlyInAnyOrder(uri1, uri2, uri3);
        }

        @Test
        @DisplayName("Should return codec")
        void shouldReturnCodec() {
            assertThat(connection.getCodec()).isEqualTo(codec);
        }

        @Test
        @DisplayName("Should return resources")
        void shouldReturnResources() {
            assertThat(connection.getResources()).isEqualTo(clientResources);
        }

        @Test
        @DisplayName("Should cache reactive commands")
        void shouldCacheReactiveCommands() {
            RedisReactiveCommands<String, String> first = connection.commands(RedisReactiveCommands.factory());
            RedisReactiveCommands<String, String> second = connection.commands(RedisReactiveCommands.factory());

            assertThat(first).isNotNull();
            assertThat(second).isSameAs(first);
        }

        @Test
        @DisplayName("Should delegate isOpen to current connection")
        void shouldDelegateIsOpen() {
            when(connection1.isOpen()).thenReturn(true);
            connection.switchTo(uri1);

            assertThat(connection.isOpen()).isTrue();
            verify(connection1).isOpen();
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Timeout Management Tests")
    class TimeoutManagementTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);
        }

        @Test
        @DisplayName("Should set timeout on all connections")
        void shouldSetTimeoutOnAllConnections() {
            Duration timeout = Duration.ofSeconds(5);
            connection.setTimeout(timeout);

            verify(connection1).setTimeout(timeout);
            verify(connection2).setTimeout(timeout);
            verify(connection3).setTimeout(timeout);
        }

        @Test
        @DisplayName("Should get timeout from current connection")
        void shouldGetTimeoutFromCurrentConnection() {
            Duration timeout = Duration.ofSeconds(10);
            when(connection1.getTimeout()).thenReturn(timeout);
            connection.switchTo(uri1);

            assertThat(connection.getTimeout()).isEqualTo(timeout);
            verify(connection1).getTimeout();
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Auto Flush Tests")
    class AutoFlushTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);
        }

        @Test
        @DisplayName("Should set auto flush on all connections")
        void shouldSetAutoFlushOnAllConnections() {
            connection.setAutoFlushCommands(false);

            verify(connection1).setAutoFlushCommands(false);
            verify(connection2).setAutoFlushCommands(false);
            verify(connection3).setAutoFlushCommands(false);
        }

        @Test
        @DisplayName("Should flush commands on current connection")
        void shouldFlushCommandsOnCurrentConnection() {
            connection.switchTo(uri1);
            connection.flushCommands();

            verify(connection1).flushCommands();
        }

        @Test
        @DisplayName("Should delegate isMulti to current connection")
        void shouldDelegateIsMulti() {
            when(connection1.isMulti()).thenReturn(true);
            connection.switchTo(uri1);

            assertThat(connection.isMulti()).isTrue();
            verify(connection1).isMulti();
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Listener Management Tests")
    class ListenerManagementTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @Mock
        private RedisConnectionStateListener stateListener;

        @Mock
        private PushListener pushListener;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);
        }

        @Test
        @DisplayName("Should add connection state listener to current connection")
        void shouldAddConnectionStateListener() {
            connection.switchTo(uri1);
            connection.addListener(stateListener);

            verify(connection1).addListener(stateListener);
        }

        @Test
        @DisplayName("Should remove connection state listener from current connection")
        void shouldRemoveConnectionStateListener() {
            connection.switchTo(uri1);
            connection.addListener(stateListener);
            connection.removeListener(stateListener);

            verify(connection1).removeListener(stateListener);
        }

        @Test
        @DisplayName("Should add push listener to current connection")
        void shouldAddPushListener() {
            connection.switchTo(uri1);
            connection.addListener(pushListener);

            verify(connection1).addListener(pushListener);
        }

        @Test
        @DisplayName("Should remove push listener from current connection")
        void shouldRemovePushListener() {
            connection.switchTo(uri1);
            connection.addListener(pushListener);
            connection.removeListener(pushListener);

            verify(connection1).removeListener(pushListener);
        }

        @Test
        @DisplayName("Should move listeners when switching databases")
        @SuppressWarnings("unchecked")
        void shouldMoveListenersWhenSwitching() {
            connection.switchTo(uri1);
            connection.addListener(stateListener);
            connection.addListener(pushListener);

            reset(connection1, connection2);

            connection.switchTo(uri2);

            verify(connection1).removeListener(stateListener);
            verify(connection1).removeListener(pushListener);
            verify(connection2).addListener(stateListener);
            verify(connection2).addListener(pushListener);
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Database Switching Tests")
    class DatabaseSwitchingTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);
        }

        @Test
        @DisplayName("Should switch to specified database")
        void shouldSwitchToDatabase() {
            connection.switchTo(uri2);
            assertThat(connection.getCurrentEndpoint()).isEqualTo(uri2);
        }

        @Test
        @DisplayName("Should not switch when already on target database")
        void shouldNotSwitchWhenAlreadyOnTarget() {
            connection.switchTo(uri1);
            RedisURI current = connection.getCurrentEndpoint();

            connection.switchTo(current);

            // Should still be on the same database
            assertThat(connection.getCurrentEndpoint()).isEqualTo(current);
        }

        @Test
        @DisplayName("Should throw exception when switching to unknown database")
        void shouldThrowWhenSwitchingToUnknownDatabase() {
            RedisURI unknownUri = RedisURI.create("redis://unknown:6379");

            assertThatThrownBy(() -> connection.switchTo(unknownUri)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Unknown endpoint");
        }

        @Test
        @DisplayName("Should hand over command queue when switching")
        void shouldHandOverCommandQueueWhenSwitching() {
            connection.switchTo(uri1);
            connection.switchTo(uri2);

            verify(endpoint1).handOverCommandQueue(endpoint2);
        }

        @Test
        @DisplayName("Should throw exception if switched to unhealthy database")
        void shouldThrowExceptionIfSwitchedToUnhealthyDatabase() {
            // Make uri2 unhealthy
            when(healthCheck2.getStatus()).thenReturn(HealthStatus.UNHEALTHY);

            assertThatThrownBy(() -> connection.switchTo(uri2)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("unhealthy");

            assertThat(connection.getCurrentEndpoint()).isNotEqualTo(uri2);
        }

        @Test
        @DisplayName("Should publish DatabaseSwitchEvent on manual switch")
        void shouldPublishDatabaseSwitchEventOnManualSwitch() {
            connection.switchTo(uri1);
            RedisURI fromUri = connection.getCurrentEndpoint();

            connection.switchTo(uri2);

            ArgumentCaptor<DatabaseSwitchEvent> eventCaptor = ArgumentCaptor.forClass(DatabaseSwitchEvent.class);
            verify(eventBus, atLeastOnce()).publish(eventCaptor.capture());

            DatabaseSwitchEvent event = eventCaptor.getValue();
            assertThat(event.getReason()).isEqualTo(SwitchReason.FORCED);
            assertThat(event.getFromDb()).isEqualTo(fromUri);
            assertThat(event.getToDb()).isEqualTo(uri2);
            assertThat(event.getSource()).isSameAs(connection);
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Failover Tests")
    class FailoverTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);
        }

        @Test
        @DisplayName("Should failover when circuit breaker opens")
        void shouldFailoverWhenCircuitBreakerOpens() {
            connection.switchTo(uri1);
            assertThat(connection.getCurrentEndpoint()).isEqualTo(uri1);

            // Capture the circuit breaker listener
            ArgumentCaptor<CircuitBreakerStateListener> listenerCaptor = ArgumentCaptor
                    .forClass(CircuitBreakerStateListener.class);
            verify(circuitBreaker1).addListener(listenerCaptor.capture());

            // Simulate circuit breaker opening
            when(circuitBreaker1.getCurrentState()).thenReturn(CircuitBreaker.State.OPEN);
            CircuitBreakerStateChangeEvent event = new CircuitBreakerStateChangeEvent(circuitBreaker1,
                    CircuitBreaker.State.CLOSED, CircuitBreaker.State.OPEN);
            listenerCaptor.getValue().onCircuitBreakerStateChange(event);

            // Should failover to another database
            assertThat(connection.getCurrentEndpoint()).isNotEqualTo(uri1);
        }

        @Test
        @DisplayName("Should failover when health status becomes unhealthy")
        void shouldFailoverWhenHealthStatusBecomesUnhealthy() {
            connection.switchTo(uri1);
            assertThat(connection.getCurrentEndpoint()).isEqualTo(uri1);

            // Capture the health status listener
            ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
            verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor.capture());

            // Simulate health status change to unhealthy
            when(healthCheck1.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
            HealthStatusChangeEvent event = new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY, HealthStatus.UNHEALTHY);
            listenerCaptor.getValue().onStatusChange(event);

            // Should failover to another database
            assertThat(connection.getCurrentEndpoint()).isNotEqualTo(uri1);
        }

        @Test
        @DisplayName("Should select database with highest weight during failover")
        void shouldSelectHighestWeightDatabaseDuringFailover() {
            connection.switchTo(uri3); // Start with lowest weight
            assertThat(connection.getCurrentEndpoint()).isEqualTo(uri3);

            // Capture the circuit breaker listener
            ArgumentCaptor<CircuitBreakerStateListener> listenerCaptor = ArgumentCaptor
                    .forClass(CircuitBreakerStateListener.class);
            verify(circuitBreaker3).addListener(listenerCaptor.capture());

            // Simulate circuit breaker opening
            when(circuitBreaker3.getCurrentState()).thenReturn(CircuitBreaker.State.OPEN);
            CircuitBreakerStateChangeEvent event = new CircuitBreakerStateChangeEvent(circuitBreaker3,
                    CircuitBreaker.State.CLOSED, CircuitBreaker.State.OPEN);
            listenerCaptor.getValue().onCircuitBreakerStateChange(event);

            // Should failover to uri1 (highest weight)
            assertThat(connection.getCurrentEndpoint()).isEqualTo(uri1);
        }

        @Test
        @DisplayName("Should not failover when non-current database becomes unhealthy")
        void shouldNotFailoverWhenNonCurrentDatabaseBecomesUnhealthy() {
            connection.switchTo(uri1);
            RedisURI currentBefore = connection.getCurrentEndpoint();

            // Capture the health status listener for uri2
            ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
            verify(healthStatusManager).registerListener(eq(uri2), listenerCaptor.capture());

            // Simulate health status change to unhealthy for uri2 (not current)
            when(healthCheck2.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
            HealthStatusChangeEvent event = new HealthStatusChangeEvent(uri2, HealthStatus.HEALTHY, HealthStatus.UNHEALTHY);
            listenerCaptor.getValue().onStatusChange(event);

            // Should remain on uri1
            assertThat(connection.getCurrentEndpoint()).isEqualTo(currentBefore);
        }

        @Test
        @DisplayName("Should publish DatabaseSwitchEvent on circuit breaker failover")
        void shouldPublishDatabaseSwitchEventOnCircuitBreakerFailover() {
            // Connection starts with uri1 (highest weight) by default
            RedisURI currentUri = connection.getCurrentEndpoint();
            assertThat(currentUri).isEqualTo(uri1);

            // Capture the circuit breaker listener
            ArgumentCaptor<CircuitBreakerStateListener> listenerCaptor = ArgumentCaptor
                    .forClass(CircuitBreakerStateListener.class);
            verify(circuitBreaker1).addListener(listenerCaptor.capture());

            // Simulate circuit breaker opening
            when(circuitBreaker1.getCurrentState()).thenReturn(CircuitBreaker.State.OPEN);
            CircuitBreakerStateChangeEvent cbEvent = new CircuitBreakerStateChangeEvent(circuitBreaker1,
                    CircuitBreaker.State.CLOSED, CircuitBreaker.State.OPEN);
            listenerCaptor.getValue().onCircuitBreakerStateChange(cbEvent);

            // Verify DatabaseSwitchEvent was published
            ArgumentCaptor<DatabaseSwitchEvent> eventCaptor = ArgumentCaptor.forClass(DatabaseSwitchEvent.class);
            verify(eventBus).publish(eventCaptor.capture());

            DatabaseSwitchEvent event = eventCaptor.getValue();
            assertThat(event.getReason()).isEqualTo(SwitchReason.CIRCUIT_BREAKER);
            assertThat(event.getFromDb()).isEqualTo(uri1);
            assertThat(event.getToDb()).isEqualTo(uri2); // Should failover to second highest weight
            assertThat(event.getSource()).isSameAs(connection);
        }

        @Test
        @DisplayName("Should publish DatabaseSwitchEvent on health check failover")
        void shouldPublishDatabaseSwitchEventOnHealthCheckFailover() {
            // Connection starts with uri1 (highest weight) by default
            RedisURI currentUri = connection.getCurrentEndpoint();
            assertThat(currentUri).isEqualTo(uri1);

            // Capture the health status listener
            ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
            verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor.capture());

            // Simulate health status change to unhealthy
            when(healthCheck1.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
            HealthStatusChangeEvent healthEvent = new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY,
                    HealthStatus.UNHEALTHY);
            listenerCaptor.getValue().onStatusChange(healthEvent);

            // Verify DatabaseSwitchEvent was published
            ArgumentCaptor<DatabaseSwitchEvent> eventCaptor = ArgumentCaptor.forClass(DatabaseSwitchEvent.class);
            verify(eventBus).publish(eventCaptor.capture());

            DatabaseSwitchEvent event = eventCaptor.getValue();
            assertThat(event.getReason()).isEqualTo(SwitchReason.HEALTH_CHECK);
            assertThat(event.getFromDb()).isEqualTo(uri1);
            assertThat(event.getToDb()).isEqualTo(uri2); // Should failover to second highest weight
            assertThat(event.getSource()).isSameAs(connection);
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Database Management Tests")
    class DatabaseManagementTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @Mock
        private StatefulRedisConnection<String, String> newConnection;

        @Mock
        private CircuitBreaker newCircuitBreaker;

        @Mock
        private HealthCheck newHealthCheck;

        @Mock
        private DatabaseEndpoint newEndpoint;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);

            when(newCircuitBreaker.getCurrentState()).thenReturn(CircuitBreaker.State.CLOSED);
            when(newHealthCheck.getStatus()).thenReturn(HealthStatus.HEALTHY);
            when(newConnection.isOpen()).thenReturn(true);
        }

        @Test
        @DisplayName("Should add new database")
        void shouldAddNewDatabase() {
            RedisURI newUri = RedisURI.create("redis://localhost:6382");
            DatabaseConfig newConfig = DatabaseConfig.builder(newUri).weight(0.1f).build();
            RedisDatabaseImpl<StatefulRedisConnection<String, String>> newDb = new RedisDatabaseImpl<>(newConfig, newConnection,
                    newEndpoint, newCircuitBreaker, newHealthCheck);

            when(connectionFactory.createDatabaseAsync(eq(newConfig), eq(healthStatusManager)))
                    .thenReturn(CompletableFuture.completedFuture(newDb));

            connection.addDatabase(newConfig);

            assertThat(connection.getEndpoints()).contains(newUri);
            verify(healthStatusManager).registerListener(eq(newUri), any());
            verify(newCircuitBreaker).addListener(any());
        }

        @Test
        @DisplayName("Should close the added database when the connection is closed while it is being connected")
        void shouldCloseAddedDatabaseWhenConnectionClosedWhileConnecting() throws Exception {
            RedisURI newUri = RedisURI.create("redis://localhost:6382");
            DatabaseConfig newConfig = DatabaseConfig.builder(newUri).weight(0.1f).build();
            RedisDatabaseImpl<StatefulRedisConnection<String, String>> newDb = new RedisDatabaseImpl<>(newConfig, newConnection,
                    newEndpoint, newCircuitBreaker, newHealthCheck);
            when(newConnection.closeAsync()).thenReturn(CompletableFuture.completedFuture(null));

            CompletableFuture<RedisDatabaseImpl<StatefulRedisConnection<String, String>>> pendingDatabase = new CompletableFuture<>();
            CountDownLatch connecting = new CountDownLatch(1);
            when(connectionFactory.createDatabaseAsync(eq(newConfig), eq(healthStatusManager))).thenAnswer(invocation -> {
                connecting.countDown();
                return pendingDatabase;
            });

            CompletableFuture<Void> addition = CompletableFuture.runAsync(() -> connection.addDatabase(newConfig));
            assertThat(connecting.await(5, TimeUnit.SECONDS)).isTrue();

            connection.close();
            pendingDatabase.complete(newDb);

            assertThatThrownBy(() -> addition.get(5, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(IllegalStateException.class).hasMessageContaining("connection is closed");
            verify(newConnection).closeAsync();
            assertThat(connection.getEndpoints()).doesNotContain(newUri);
        }

        @Test
        @DisplayName("Should throw when adding database with null config")
        void shouldThrowWhenAddingDatabaseWithNullConfig() {
            assertThatThrownBy(() -> connection.addDatabase(null)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("DatabaseConfig must not be null");
        }

        @Test
        @DisplayName("Should throw when adding database that already exists")
        void shouldThrowWhenAddingDatabaseThatAlreadyExists() {
            DatabaseConfig existingConfig = DatabaseConfig.builder(uri1).weight(1.0f).build();

            assertThatThrownBy(() -> connection.addDatabase(existingConfig)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Database already exists");
        }

        @Test
        @DisplayName("Should remove database")
        void shouldRemoveDatabase() {
            connection.switchTo(uri1); // Make sure we're not on uri2

            connection.removeDatabase(uri2);

            assertThat(connection.getEndpoints()).doesNotContain(uri2);
            verify(healthStatusManager).unregisterListener(eq(uri2), any());
            verify(healthStatusManager).remove(uri2);
            verify(connection2).closeAsync();
        }

        @Test
        @DisplayName("Should throw when removing null database")
        void shouldThrowWhenRemovingNullDatabase() {
            assertThatThrownBy(() -> connection.removeDatabase(null)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("RedisURI must not be null");
        }

        @Test
        @DisplayName("Should throw when removing current database")
        void shouldThrowWhenRemovingCurrentDatabase() {
            connection.switchTo(uri1);

            assertThatThrownBy(() -> connection.removeDatabase(uri1)).isInstanceOf(UnsupportedOperationException.class)
                    .hasMessageContaining("Cannot remove the currently active database");
        }

        @Test
        @DisplayName("Should throw when removing unknown database")
        void shouldThrowWhenRemovingUnknownDatabase() {
            RedisURI unknownUri = RedisURI.create("redis://unknown:6379");

            assertThatThrownBy(() -> connection.removeDatabase(unknownUri)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Database not found");
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Health Status Tests")
    class HealthStatusTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);
        }

        @Test
        @DisplayName("Should return true when database is healthy and circuit breaker is closed")
        void shouldReturnTrueWhenDatabaseIsHealthy() {
            when(healthCheck1.getStatus()).thenReturn(HealthStatus.HEALTHY);
            when(circuitBreaker1.getCurrentState()).thenReturn(CircuitBreaker.State.CLOSED);

            assertThat(connection.isHealthy(uri1)).isTrue();
        }

        @Test
        @DisplayName("Should return false when database is unhealthy")
        void shouldReturnFalseWhenDatabaseIsUnhealthy() {
            when(healthCheck1.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
            when(circuitBreaker1.getCurrentState()).thenReturn(CircuitBreaker.State.CLOSED);

            assertThat(connection.isHealthy(uri1)).isFalse();
        }

        @Test
        @DisplayName("Should return false when circuit breaker is open")
        void shouldReturnFalseWhenCircuitBreakerIsOpen() {
            when(healthCheck1.getStatus()).thenReturn(HealthStatus.HEALTHY);
            when(circuitBreaker1.getCurrentState()).thenReturn(CircuitBreaker.State.OPEN);

            assertThat(connection.isHealthy(uri1)).isFalse();
        }

        @Test
        @DisplayName("Should throw when checking health of unknown endpoint")
        void shouldThrowWhenCheckingHealthOfUnknownEndpoint() {
            RedisURI unknownUri = RedisURI.create("redis://unknown:6379");

            assertThatThrownBy(() -> connection.isHealthy(unknownUri)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Unknown endpoint");
        }

        @Test
        @DisplayName("Should get database by URI")
        void shouldGetDatabaseByUri() {
            RedisDatabaseImpl<StatefulRedisConnection<String, String>> database = connection.getDatabase(uri1);

            assertThat(database).isNotNull();
            assertThat(database.getRedisURI()).isEqualTo(uri1);
        }

        @Test
        @DisplayName("Should throw when getting unknown database")
        void shouldThrowWhenGettingUnknownDatabase() {
            RedisURI unknownUri = RedisURI.create("redis://unknown:6379");

            assertThatThrownBy(() -> connection.getDatabase(unknownUri)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Unknown endpoint");
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Command Dispatch Tests")
    class CommandDispatchTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @Mock
        private RedisCommand<String, String, String> command;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);
        }

        @Test
        @DisplayName("Should dispatch command to current connection")
        void shouldDispatchCommandToCurrentConnection() {
            connection.switchTo(uri1);
            connection.dispatch(command);

            verify(connection1).dispatch(command);
        }

        @Test
        @DisplayName("Should dispatch collection of commands to current connection")
        void shouldDispatchCollectionToCurrentConnection() {
            connection.switchTo(uri1);
            Collection<RedisCommand<String, String, ?>> commands = Collections.singletonList(command);
            connection.dispatch(commands);

            verify(connection1).dispatch(commands);
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Close Tests")
    class CloseTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null);
        }

        @Test
        @DisplayName("Should close all connections")
        void shouldCloseAllConnections() {
            connection.close();

            verify(connection1).closeAsync();
            verify(connection2).closeAsync();
            verify(connection3).closeAsync();
            verify(healthStatusManager).close();
        }

        @Test
        @DisplayName("Should close all connections asynchronously")
        void shouldCloseAllConnectionsAsync() {
            CompletableFuture<Void> future = connection.closeAsync();

            assertThat(future).isNotNull();
            verify(connection1).closeAsync();
            verify(connection2).closeAsync();
            verify(connection3).closeAsync();
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Command Interface Tests")
    class CommandInterfaceTests {

        private StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection;

        @BeforeEach
        void setUp() {
            connection = new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec, connectionFactory,
                    healthStatusManager, null, MultiDbOptions.builder().build());
        }

        @Test
        @DisplayName("Should provide sync commands")
        void shouldProvideSyncCommands() {
            assertThat(connection.sync()).isNotNull();
        }

        @Test
        @DisplayName("Should provide async commands")
        void shouldProvideAsyncCommands() {
            assertThat(connection.async()).isNotNull();
        }

        @Test
        @DisplayName("Should provide reactive commands")
        void shouldProvideReactiveCommands() {
            assertThat(connection.reactive()).isNotNull();
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Failback Tests")
    class FailbackTests {

        @Test
        @DisplayName("Should schedule failback task when failback is enabled")
        void shouldScheduleFailbackTaskWhenEnabled() {
            // Given: MultiDbOptions with failback enabled
            MultiDbOptions options = MultiDbOptions.builder().failbackSupported(true)
                    .failbackCheckInterval(Durations.ONE_MINUTE).build();

            // When: Create connection
            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Then: Failback task should be scheduled
                verify(eventExecutorGroup).scheduleAtFixedRate(any(Runnable.class), eq(60000L), eq(60000L),
                        eq(TimeUnit.MILLISECONDS));
            }
        }

        @Test
        @DisplayName("Should not schedule failback task when failback is disabled")
        void shouldNotScheduleFailbackTaskWhenDisabled() {
            // Given: MultiDbOptions with failback disabled
            MultiDbOptions options = MultiDbOptions.builder().failbackSupported(false).build();

            // When: Create connection
            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Then: Failback task should not be scheduled
                verify(eventExecutorGroup, never()).scheduleAtFixedRate(any(Runnable.class), anyLong(), anyLong(),
                        any(TimeUnit.class));
            }
        }

        @Test
        @DisplayName("Should use default failback interval when not specified")
        void shouldUseDefaultFailbackInterval() {
            // Given: MultiDbOptions with default settings
            MultiDbOptions options = MultiDbOptions.create();

            // When: Create connection
            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Then: Failback task should be scheduled with default interval (120000ms)
                verify(eventExecutorGroup).scheduleAtFixedRate(any(Runnable.class), eq(120000L), eq(120000L),
                        eq(TimeUnit.MILLISECONDS));
            }
        }

        @Test
        @DisplayName("Should use custom failback interval")
        void shouldUseCustomFailbackInterval() {
            // Given: MultiDbOptions with custom interval
            MultiDbOptions options = MultiDbOptions.builder().failbackSupported(true)
                    .failbackCheckInterval(Duration.ofSeconds(30)).build();

            // When: Create connection
            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Then: Failback task should be scheduled with custom interval
                verify(eventExecutorGroup).scheduleAtFixedRate(any(Runnable.class), eq(30000L), eq(30000L),
                        eq(TimeUnit.MILLISECONDS));
            }
        }

        @Test
        @DisplayName("Should throw exception when MultiDbOptions is null")
        void shouldThrowExceptionWhenMultiDbOptionsIsNull() {
            // When/Then: Create connection with null options should throw exception
            assertThatThrownBy(() -> new StatefulRedisMultiDbConnectionImpl<>(null, databases, clientResources, codec,
                    connectionFactory, healthStatusManager, null, null)).isInstanceOf(IllegalArgumentException.class)
                            .hasMessageContaining("multiDbOptions must not be null");
        }

        @Test
        @DisplayName("Should failback when a database weight is increased to be higher than current database")
        void shouldFailbackWhenDatabaseWeightIsIncreasedToBeHigher() {
            // Given: MultiDbOptions with failback enabled
            MultiDbOptions options = MultiDbOptions.builder().failbackSupported(true)
                    .failbackCheckInterval(Duration.ofSeconds(30)).build();

            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Capture the failback task
                ArgumentCaptor<Runnable> failbackTaskCaptor = ArgumentCaptor.forClass(Runnable.class);
                verify(eventExecutorGroup).scheduleAtFixedRate(failbackTaskCaptor.capture(), anyLong(), anyLong(),
                        any(TimeUnit.class));

                // Start with db1 (weight 1.0)
                assertThat(connection.getCurrentEndpoint()).isEqualTo(uri1);
                assertThat(connection.getDatabase(uri1).getWeight()).isEqualTo(1.0f);

                // Increase db3's weight to be higher than db2's weight
                // db3 initially has weight 0.25, increase it to 1.5
                connection.getDatabase(uri3).setWeight(1.5f);
                assertThat(connection.getDatabase(uri3).getWeight()).isEqualTo(1.5f);

                // Execute the periodic failback check
                failbackTaskCaptor.getValue().run();

                // Then: Should failback to db3 (now has highest weight of 1.5)
                assertThat(connection.getCurrentEndpoint()).isEqualTo(uri3);

                // Verify DatabaseSwitchEvent was published with FAILBACK reason
                ArgumentCaptor<DatabaseSwitchEvent> eventCaptor = ArgumentCaptor.forClass(DatabaseSwitchEvent.class);
                verify(eventBus, atLeastOnce()).publish(eventCaptor.capture());

                // Find the failback event (there may be multiple switch events)
                DatabaseSwitchEvent failbackEvent = eventCaptor.getAllValues().stream()
                        .filter(event -> event.getReason() == SwitchReason.FAILBACK).findFirst().orElse(null);

                assertThat(failbackEvent).isNotNull();
                assertThat(failbackEvent.getFromDb()).isEqualTo(uri1);
                assertThat(failbackEvent.getToDb()).isEqualTo(uri3);
                assertThat(failbackEvent.getSource()).isSameAs(connection);
            }
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("All Databases Unhealthy Event Tests")
    class AllDatabasesUnhealthyEventTests {

        @Test
        @DisplayName("Should retry failover and publish event with incremented attempt count")
        void shouldRetryFailoverAndIncrementAttemptCount() {
            Duration retryDelay = Duration.ofMillis(100);
            MultiDbOptions options = MultiDbOptions.builder().failbackSupported(false)
                    .delayInBetweenFailoverAttempts(retryDelay).build();

            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Capture the health status listener for uri1
                ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
                verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor.capture());

                // Now make all databases unhealthy
                when(healthCheck1.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck2.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck3.getStatus()).thenReturn(HealthStatus.UNHEALTHY);

                // Capture the scheduled retry task
                ArgumentCaptor<Runnable> retryTaskCaptor = ArgumentCaptor.forClass(Runnable.class);

                // Trigger first failover
                HealthStatusChangeEvent healthEvent = new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY,
                        HealthStatus.UNHEALTHY);
                listenerCaptor.getValue().onStatusChange(healthEvent);

                // Verify first retry was scheduled
                verify(eventExecutorGroup).schedule(retryTaskCaptor.capture(), eq(retryDelay.toMillis()),
                        eq(TimeUnit.MILLISECONDS));

                // Execute the retry task (simulating the delay elapsed)
                retryTaskCaptor.getValue().run();

                // Verify second retry was scheduled (since all DBs still unhealthy)
                verify(eventExecutorGroup, times(2)).schedule(any(Runnable.class), eq(retryDelay.toMillis()),
                        eq(TimeUnit.MILLISECONDS));

                // Verify events were published with incrementing attempt counts
                ArgumentCaptor<AllDatabasesUnhealthyEvent> eventCaptor = ArgumentCaptor
                        .forClass(AllDatabasesUnhealthyEvent.class);
                verify(eventBus, atLeast(2)).publish(eventCaptor.capture());

                List<AllDatabasesUnhealthyEvent> events = eventCaptor.getAllValues();
                assertThat(events).hasSizeGreaterThanOrEqualTo(2);
                assertThat(events.get(0).getFailedAttempts()).isEqualTo(1);
                assertThat(events.get(1).getFailedAttempts()).isEqualTo(2);
            }
        }

        @Test
        @DisplayName("Should use default delay when not configured")
        void shouldUseDefaultDelayWhenNotConfigured() {
            // Use default options (12 seconds delay)
            MultiDbOptions options = MultiDbOptions.builder().failbackSupported(false).build();

            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Capture the health status listener for uri1
                ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
                verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor.capture());

                // Now make all databases unhealthy
                when(healthCheck1.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck2.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck3.getStatus()).thenReturn(HealthStatus.UNHEALTHY);

                // Trigger failover via health status change
                HealthStatusChangeEvent healthEvent = new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY,
                        HealthStatus.UNHEALTHY);
                listenerCaptor.getValue().onStatusChange(healthEvent);

                // Then: Retry task should be scheduled with default delay (12 seconds)
                verify(eventExecutorGroup).schedule(any(Runnable.class), eq(12000L), eq(TimeUnit.MILLISECONDS));
            }
        }

        @Test
        @DisplayName("Should not schedule duplicate retry tasks when multiple failover triggers occur")
        void shouldNotScheduleDuplicateRetryTasks() {
            MultiDbOptions options = MultiDbOptions.builder().failbackSupported(false)
                    .delayInBetweenFailoverAttempts(Duration.ofSeconds(5)).build();

            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Capture the health status listeners
                ArgumentCaptor<HealthStatusListener> listenerCaptor1 = ArgumentCaptor.forClass(HealthStatusListener.class);
                ArgumentCaptor<HealthStatusListener> listenerCaptor2 = ArgumentCaptor.forClass(HealthStatusListener.class);
                verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor1.capture());
                verify(healthStatusManager).registerListener(eq(uri2), listenerCaptor2.capture());

                // Now make all databases unhealthy
                when(healthCheck1.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck2.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck3.getStatus()).thenReturn(HealthStatus.UNHEALTHY);

                // Trigger multiple failovers from different health status changes
                HealthStatusChangeEvent healthEvent1 = new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY,
                        HealthStatus.UNHEALTHY);
                HealthStatusChangeEvent healthEvent2 = new HealthStatusChangeEvent(uri2, HealthStatus.HEALTHY,
                        HealthStatus.UNHEALTHY);

                listenerCaptor1.getValue().onStatusChange(healthEvent1);
                listenerCaptor2.getValue().onStatusChange(healthEvent2);

                // Then: Only one retry task should be scheduled (lock-free ensures single scheduling)
                verify(eventExecutorGroup, times(1)).schedule(any(Runnable.class), anyLong(), eq(TimeUnit.MILLISECONDS));
            }
        }

        @Test
        @DisplayName("Should reset attempt counter when a healthy database is found")
        void shouldResetAttemptCounterWhenHealthyDatabaseFound() {
            Duration retryDelay = Duration.ofMillis(100);
            MultiDbOptions options = MultiDbOptions.builder().failbackSupported(false)
                    .delayInBetweenFailoverAttempts(retryDelay).build();

            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Capture the health status listeners
                ArgumentCaptor<HealthStatusListener> listenerCaptor1 = ArgumentCaptor.forClass(HealthStatusListener.class);
                ArgumentCaptor<HealthStatusListener> listenerCaptor2 = ArgumentCaptor.forClass(HealthStatusListener.class);
                verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor1.capture());
                verify(healthStatusManager).registerListener(eq(uri2), listenerCaptor2.capture());

                // Make all databases unhealthy
                when(healthCheck1.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck2.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck3.getStatus()).thenReturn(HealthStatus.UNHEALTHY);

                // Capture the scheduled retry tasks
                ArgumentCaptor<Runnable> retryTaskCaptor = ArgumentCaptor.forClass(Runnable.class);

                // Trigger first failover - all unhealthy, attempt count = 1
                HealthStatusChangeEvent healthEvent1 = new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY,
                        HealthStatus.UNHEALTHY);
                listenerCaptor1.getValue().onStatusChange(healthEvent1);

                verify(eventExecutorGroup).schedule(retryTaskCaptor.capture(), eq(retryDelay.toMillis()),
                        eq(TimeUnit.MILLISECONDS));

                // Now make db2 healthy before retry executes
                when(healthCheck2.getStatus()).thenReturn(HealthStatus.HEALTHY);

                // Execute the retry task - should find healthy db2 and reset counter
                retryTaskCaptor.getValue().run();

                // Make db2 unhealthy again (all databases now unhealthy)
                when(healthCheck2.getStatus()).thenReturn(HealthStatus.UNHEALTHY);

                // Trigger failover from db2 (which is now the active database after successful failover)
                HealthStatusChangeEvent healthEvent2 = new HealthStatusChangeEvent(uri2, HealthStatus.HEALTHY,
                        HealthStatus.UNHEALTHY);
                listenerCaptor2.getValue().onStatusChange(healthEvent2);

                // Verify AllDatabasesUnhealthyEvent events - filter from all published events
                ArgumentCaptor<Event> eventCaptor = ArgumentCaptor.forClass(Event.class);
                verify(eventBus, atLeast(2)).publish(eventCaptor.capture());

                List<AllDatabasesUnhealthyEvent> unhealthyEvents = eventCaptor.getAllValues().stream()
                        .filter(e -> e instanceof AllDatabasesUnhealthyEvent).map(e -> (AllDatabasesUnhealthyEvent) e)
                        .collect(java.util.stream.Collectors.toList());

                // First event: attempt 1, then after reset, new event: attempt 1 again
                assertThat(unhealthyEvents).hasSizeGreaterThanOrEqualTo(2);
                assertThat(unhealthyEvents.get(0).getFailedAttempts()).isEqualTo(1);
                assertThat(unhealthyEvents.get(1).getFailedAttempts()).isEqualTo(1);
            }
        }

        @Test
        @DisplayName("Should publish AllDatabasesUnhealthyEvent with correct data when no healthy database is found")
        void shouldPublishEventWithCorrectDataWhenNoHealthyDatabaseFound() {
            MultiDbOptions options = MultiDbOptions.builder().failbackSupported(false)
                    .delayInBetweenFailoverAttempts(Duration.ofMillis(100)).build();

            try (StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options)) {

                // Capture the health status listener for uri1
                ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
                verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor.capture());

                // Now make all databases unhealthy
                when(healthCheck1.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck2.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
                when(healthCheck3.getStatus()).thenReturn(HealthStatus.UNHEALTHY);

                // Trigger failover via health status change
                HealthStatusChangeEvent healthEvent = new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY,
                        HealthStatus.UNHEALTHY);
                listenerCaptor.getValue().onStatusChange(healthEvent);

                // Then: AllDatabasesUnhealthyEvent should be published with correct data
                ArgumentCaptor<AllDatabasesUnhealthyEvent> eventCaptor = ArgumentCaptor
                        .forClass(AllDatabasesUnhealthyEvent.class);
                verify(eventBus, atLeastOnce()).publish(eventCaptor.capture());

                AllDatabasesUnhealthyEvent event = eventCaptor.getValue();
                assertThat(event.getFailedAttempts()).isEqualTo(1);
                assertThat(event.getSource()).isSameAs(connection);
                assertThat(event.getUnhealthyDatabases()).hasSize(3);
                // Verify URIs are included (using host:port comparison since ImmutableRedisURI wraps the original)
                List<String> hostPorts = event.getUnhealthyDatabases().stream().map(uri -> uri.getHost() + ":" + uri.getPort())
                        .collect(java.util.stream.Collectors.toList());
                assertThat(hostPorts).containsExactlyInAnyOrder("localhost:6379", "localhost:6380", "localhost:6381");
            }
        }

    }

    @Nested
    @Tag(UNIT_TEST)
    @DisplayName("Cleanup After Close Tests")
    class CleanupAfterCloseTests {

        @Mock
        private ScheduledFuture<Object> retryFuture;

        @Mock
        private ScheduledFuture<Object> successorRetryFuture;

        private final Duration retryDelay = Duration.ofMillis(100);

        private final MultiDbOptions options = MultiDbOptions.builder().failbackSupported(false)
                .delayInBetweenFailoverAttempts(retryDelay).build();

        @BeforeEach
        void setUp() {
            doReturn(retryFuture).when(eventExecutorGroup).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
        }

        private void makeAllDatabasesUnhealthy() {
            when(healthCheck1.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
            when(healthCheck2.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
            when(healthCheck3.getStatus()).thenReturn(HealthStatus.UNHEALTHY);
        }

        @Test
        @DisplayName("Should cancel pending failover retry on close and not reschedule it")
        void shouldNotRescheduleFailoverRetryAfterClose() {
            StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options);

            ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
            verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor.capture());

            makeAllDatabasesUnhealthy();
            listenerCaptor.getValue()
                    .onStatusChange(new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY, HealthStatus.UNHEALTHY));

            ArgumentCaptor<Runnable> retryTaskCaptor = ArgumentCaptor.forClass(Runnable.class);
            verify(eventExecutorGroup).schedule(retryTaskCaptor.capture(), eq(retryDelay.toMillis()),
                    eq(TimeUnit.MILLISECONDS));

            connection.close();

            verify(retryFuture).cancel(false);

            clearInvocations(eventExecutorGroup, eventBus);

            // the retry task may already be running when close() is called
            retryTaskCaptor.getValue().run();

            verify(eventExecutorGroup, never()).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
            verify(eventBus, never()).publish(any(AllDatabasesUnhealthyEvent.class));
        }

        @Test
        @DisplayName("Should cancel failover retry when close races with scheduling it")
        void shouldCancelFailoverRetryWhenCloseRacesWithScheduling() {
            StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options);

            ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
            verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor.capture());

            // close() runs while the retry is being scheduled, before its future is stored
            doAnswer(invocation -> {
                connection.close();
                return retryFuture;
            }).when(eventExecutorGroup).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));

            makeAllDatabasesUnhealthy();
            listenerCaptor.getValue()
                    .onStatusChange(new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY, HealthStatus.UNHEALTHY));

            verify(retryFuture).cancel(false);
        }

        @Test
        @DisplayName("Should cancel failover retry when an event subscriber closes the connection on the publishing thread")
        void shouldCancelFailoverRetryWhenSubscriberClosesConnectionDuringPublication() {
            StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options);

            ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
            verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor.capture());

            // a synchronous event bus delivers the event on the scheduling thread, before the retry future exists
            doAnswer(invocation -> {
                connection.close();
                return null;
            }).when(eventBus).publish(any(AllDatabasesUnhealthyEvent.class));

            makeAllDatabasesUnhealthy();
            listenerCaptor.getValue()
                    .onStatusChange(new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY, HealthStatus.UNHEALTHY));

            verify(retryFuture).cancel(false);
        }

        @Test
        @DisplayName("Should cancel the successor retry when a retry runs before its own future is stored")
        void shouldCancelSuccessorRetryWhenRetryRunsBeforeItsFutureIsStored() {
            StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options);

            ArgumentCaptor<HealthStatusListener> listenerCaptor = ArgumentCaptor.forClass(HealthStatusListener.class);
            verify(healthStatusManager).registerListener(eq(uri1), listenerCaptor.capture());

            // the first retry runs on the executor before schedule() returns to its caller, and schedules a successor
            AtomicInteger scheduleCalls = new AtomicInteger();
            doAnswer(invocation -> {
                if (scheduleCalls.incrementAndGet() == 1) {
                    invocation.<Runnable> getArgument(0).run();
                    return retryFuture;
                }
                return successorRetryFuture;
            }).when(eventExecutorGroup).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));

            makeAllDatabasesUnhealthy();
            listenerCaptor.getValue()
                    .onStatusChange(new HealthStatusChangeEvent(uri1, HealthStatus.HEALTHY, HealthStatus.UNHEALTHY));
            assertThat(scheduleCalls.get()).isEqualTo(2);

            connection.close();

            verify(successorRetryFuture).cancel(false);
        }

        @Test
        @DisplayName("Should cancel failover retry scheduled by the constructor when no healthy database is available")
        void shouldCancelFailoverRetryWhenConstructorFails() {
            makeAllDatabasesUnhealthy();

            assertThatThrownBy(() -> new StatefulRedisMultiDbConnectionImpl<>(db1, databases, clientResources, codec,
                    connectionFactory, healthStatusManager, null, options)).isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("No healthy database available");

            ArgumentCaptor<Runnable> retryTaskCaptor = ArgumentCaptor.forClass(Runnable.class);
            verify(eventExecutorGroup).schedule(retryTaskCaptor.capture(), eq(retryDelay.toMillis()),
                    eq(TimeUnit.MILLISECONDS));
            verify(retryFuture).cancel(false);

            clearInvocations(eventExecutorGroup, eventBus);

            retryTaskCaptor.getValue().run();

            verify(eventExecutorGroup, never()).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
            verify(eventBus, never()).publish(any(AllDatabasesUnhealthyEvent.class));
        }

        @Test
        @DisplayName("Should unregister the same listener instances when the constructor fails")
        void shouldUnregisterRegisteredListenersWhenConstructorFails() {
            makeAllDatabasesUnhealthy();

            assertThatThrownBy(() -> new StatefulRedisMultiDbConnectionImpl<>(db1, databases, clientResources, codec,
                    connectionFactory, healthStatusManager, null, options)).isInstanceOf(IllegalStateException.class);

            ArgumentCaptor<HealthStatusListener> registeredHealthListener = ArgumentCaptor.forClass(HealthStatusListener.class);
            verify(healthStatusManager).registerListener(eq(uri1), registeredHealthListener.capture());
            verify(healthStatusManager).unregisterListener(uri1, registeredHealthListener.getValue());

            ArgumentCaptor<CircuitBreakerStateListener> registeredCircuitBreakerListener = ArgumentCaptor
                    .forClass(CircuitBreakerStateListener.class);
            verify(circuitBreaker1).addListener(registeredCircuitBreakerListener.capture());
            verify(circuitBreaker1).removeListener(registeredCircuitBreakerListener.getValue());
        }

        @Test
        @DisplayName("Should unregister the same listener instances when a database is removed")
        void shouldUnregisterRegisteredListenersWhenDatabaseIsRemoved() {
            StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    null, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options);

            connection.removeDatabase(uri2);

            ArgumentCaptor<HealthStatusListener> registeredHealthListener = ArgumentCaptor.forClass(HealthStatusListener.class);
            verify(healthStatusManager).registerListener(eq(uri2), registeredHealthListener.capture());
            verify(healthStatusManager).unregisterListener(uri2, registeredHealthListener.getValue());

            ArgumentCaptor<CircuitBreakerStateListener> registeredCircuitBreakerListener = ArgumentCaptor
                    .forClass(CircuitBreakerStateListener.class);
            verify(circuitBreaker2).addListener(registeredCircuitBreakerListener.capture());
            verify(circuitBreaker2).removeListener(registeredCircuitBreakerListener.getValue());
        }

        @Test
        @DisplayName("Should reject switching database after close")
        void shouldRejectSwitchAfterClose() {
            StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    db1, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options);
            connection.close();

            assertThatThrownBy(() -> connection.switchTo(uri2)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("connection is closed");

            assertThat(connection.getCurrentEndpoint()).isEqualTo(uri1);
            verify(eventBus, never()).publish(any(DatabaseSwitchEvent.class));
        }

        @Test
        @DisplayName("Should reject adding a database after close without creating a connection")
        void shouldRejectAddDatabaseAfterClose() {
            StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    db1, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options);
            connection.close();

            RedisURI newUri = RedisURI.create("redis://localhost:6382");
            assertThatThrownBy(() -> connection.addDatabase(newUri, 1.0f)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("connection is closed");

            verify(connectionFactory, never()).createDatabaseAsync(any(), any());
            verify(healthStatusManager, never()).registerListener(eq(newUri), any());
        }

        @Test
        @DisplayName("Should reject removing a database after close")
        void shouldRejectRemoveDatabaseAfterClose() {
            StatefulRedisMultiDbConnectionImpl<StatefulRedisConnection<String, String>, String, String> connection = new StatefulRedisMultiDbConnectionImpl<>(
                    db1, databases, clientResources, codec, connectionFactory, healthStatusManager, null, options);
            connection.close();

            assertThatThrownBy(() -> connection.removeDatabase(uri2)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("connection is closed");

            verify(healthStatusManager, never()).remove(uri2);
            verify(healthStatusManager, never()).unregisterListener(eq(uri2), any());
        }

    }

    @Nested
    @DisplayName("Weight Management Tests")
    class WeightManagementTests {

        @Test
        @DisplayName("Should get initial weight from config")
        void shouldGetInitialWeightFromConfig() {
            // Then: Weight should be 1.0f as set in setUp
            assertThat(db1.getWeight()).isEqualTo(1.0f);
        }

        @Test
        @DisplayName("Should set and get weight")
        void shouldSetAndGetWeight() {
            // When: Set weight to 2.5f
            db1.setWeight(2.5f);

            // Then: Weight should be updated
            assertThat(db1.getWeight()).isEqualTo(2.5f);
        }

        @Test
        @DisplayName("Should update weight multiple times")
        void shouldUpdateWeightMultipleTimes() {
            // When: Update weight multiple times
            db1.setWeight(1.5f);
            assertThat(db1.getWeight()).isEqualTo(1.5f);

            db1.setWeight(3.0f);
            assertThat(db1.getWeight()).isEqualTo(3.0f);

            db1.setWeight(0.5f);
            assertThat(db1.getWeight()).isEqualTo(0.5f);
        }

        @Test
        @DisplayName("Should throw on zero weight")
        void shouldThrowOnZeroWeight() {
            // When: Set weight to 0
            // Then: Should throw exception
            assertThrows(IllegalArgumentException.class, () -> db1.setWeight(0.0f));
        }

        @Test
        @DisplayName("Should throw on negative weight")
        void shouldThrowOnNegativeWeight() {
            // When: Set weight to negative value
            // Then: Should throw exception
            assertThrows(IllegalArgumentException.class, () -> db1.setWeight(-1.0f));
        }

        @Test
        @DisplayName("Should handle very large weight values")
        void shouldHandleVeryLargeWeightValues() {
            // When: Set weight to very large value
            db1.setWeight(Float.MAX_VALUE);

            // Then: Weight should be set
            assertThat(db1.getWeight()).isEqualTo(Float.MAX_VALUE);
        }

        @Test
        @DisplayName("Should handle very small positive weight values")
        void shouldHandleVerySmallPositiveWeightValues() {
            // When: Set weight to very small positive value
            db1.setWeight(0.001f);

            // Then: Weight should be set
            assertThat(db1.getWeight()).isEqualTo(0.001f);
        }

    }

}
