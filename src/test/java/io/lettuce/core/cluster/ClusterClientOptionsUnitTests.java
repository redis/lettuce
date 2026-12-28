package io.lettuce.core.cluster;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.MaintNotificationsConfig;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;
import io.lettuce.core.json.JsonParser;
import io.lettuce.core.protocol.Command;
import io.lettuce.core.protocol.CommandType;
import io.lettuce.core.protocol.ProtocolVersion;
import io.lettuce.core.protocol.ReadOnlyCommands;
import io.lettuce.core.protocol.RedisCommand;

/**
 * Unit tests for {@link ClusterClientOptions}.
 *
 * @author Mark Paluch
 * @author Maksym Veselov
 */
@Tag(UNIT_TEST)
class ClusterClientOptionsUnitTests {

    @Test
    void testCopy() {

        Predicate<RedisClusterNode> nodeFilter = it -> true;
        ClusterClientOptions options = ClusterClientOptions.builder().autoReconnect(false).requestQueueSize(100)
                .suspendReconnectOnProtocolFailure(true).maxRedirects(1234).validateClusterNodeMembership(false)
                .readOnlyCommands(command -> command.getType() == CommandType.PING).protocolVersion(ProtocolVersion.RESP2)
                .nodeFilter(nodeFilter).build();

        ClusterClientOptions copy = ClusterClientOptions.copyOf(options);

        assertThat(copy.getProtocolVersion()).isEqualTo(options.getProtocolVersion());
        assertThat(copy.getRefreshPeriod()).isEqualTo(options.getRefreshPeriod());
        assertThat(copy.isCloseStaleConnections()).isEqualTo(options.isCloseStaleConnections());
        assertThat(copy.isRefreshClusterView()).isEqualTo(options.isRefreshClusterView());
        assertThat(copy.isValidateClusterNodeMembership()).isEqualTo(options.isValidateClusterNodeMembership());
        assertThat(copy.getRequestQueueSize()).isEqualTo(options.getRequestQueueSize());
        assertThat(copy.isAutoReconnect()).isEqualTo(options.isAutoReconnect());
        assertThat(copy.isSuspendReconnectOnProtocolFailure()).isEqualTo(options.isSuspendReconnectOnProtocolFailure());
        assertThat(copy.getMaxRedirects()).isEqualTo(options.getMaxRedirects());
        assertThat(copy.getScriptCharset()).isEqualTo(StandardCharsets.UTF_8);
        assertThat(copy.getNodeFilter()).isEqualTo(nodeFilter);
        assertThat(copy.getReadOnlyCommands().isReadOnly(new Command<>(CommandType.GET, null))).isFalse();
        assertThat(copy.getReadOnlyCommands().isReadOnly(new Command<>(CommandType.PING, null))).isTrue();
    }

    @Test
    void testDefault() {

        ClusterClientOptions options = ClusterClientOptions.builder().build();

        assertThat(options.getReadOnlyCommands().isReadOnly(new Command<>(CommandType.SET, null))).isFalse();
        assertThat(options.getReadOnlyCommands().isReadOnly(new Command<>(CommandType.PUBLISH, null))).isTrue();
        assertThat(options.getReadOnlyCommands().isReadOnly(new Command<>(CommandType.GET, null))).isTrue();
    }

    @Test
    void builderFromDefaultClientOptions() {

        ClientOptions clientOptions = ClientOptions.builder().build();
        ClusterClientOptions clusterClientOptions = ClusterClientOptions.builder(clientOptions).build();

        assertThat(clusterClientOptions.getProtocolVersion()).isEqualTo(clusterClientOptions.getProtocolVersion());
        assertThat(clusterClientOptions.getDisconnectedBehavior()).isEqualTo(clusterClientOptions.getDisconnectedBehavior());
        assertThat(clusterClientOptions.getSslOptions()).isEqualTo(clusterClientOptions.getSslOptions());
        assertThat(clusterClientOptions.getTimeoutOptions()).isEqualTo(clusterClientOptions.getTimeoutOptions());
        assertThat(clusterClientOptions.getRequestQueueSize()).isEqualTo(clusterClientOptions.getRequestQueueSize());
        assertThat(clusterClientOptions.isAutoReconnect()).isEqualTo(clusterClientOptions.isAutoReconnect());
        assertThat(clusterClientOptions.isCloseStaleConnections()).isEqualTo(clusterClientOptions.isCloseStaleConnections());
        assertThat(clusterClientOptions.isPublishOnScheduler()).isEqualTo(clusterClientOptions.isPublishOnScheduler());
        assertThat(clusterClientOptions.isSuspendReconnectOnProtocolFailure())
                .isEqualTo(clusterClientOptions.isSuspendReconnectOnProtocolFailure());
        assertThat(clusterClientOptions.getScriptCharset()).isEqualTo(clusterClientOptions.getScriptCharset());
        assertThat(clusterClientOptions.mutate()).isNotNull();
    }

    @Test
    void builderFromClusterClientOptions() {

        ClusterClientOptions options = ClusterClientOptions.builder().maxRedirects(1234).validateClusterNodeMembership(false)
                .scriptCharset(StandardCharsets.US_ASCII).readOnlyCommands(command -> command.getType() == CommandType.PING)
                .build();

        ClusterClientOptions copy = ClusterClientOptions.builder(options).build();

        assertThat(copy.getRefreshPeriod()).isEqualTo(options.getRefreshPeriod());
        assertThat(copy.isCloseStaleConnections()).isEqualTo(options.isCloseStaleConnections());
        assertThat(copy.isRefreshClusterView()).isEqualTo(options.isRefreshClusterView());
        assertThat(copy.isValidateClusterNodeMembership()).isEqualTo(options.isValidateClusterNodeMembership());
        assertThat(copy.getRequestQueueSize()).isEqualTo(options.getRequestQueueSize());
        assertThat(copy.isAutoReconnect()).isEqualTo(options.isAutoReconnect());
        assertThat(copy.isSuspendReconnectOnProtocolFailure()).isEqualTo(options.isSuspendReconnectOnProtocolFailure());
        assertThat(copy.getMaxRedirects()).isEqualTo(options.getMaxRedirects());
        assertThat(copy.getScriptCharset()).isEqualTo(options.getScriptCharset());
        assertThat(copy.getReadOnlyCommands().isReadOnly(new Command<>(CommandType.GET, null))).isFalse();
        assertThat(copy.getReadOnlyCommands().isReadOnly(new Command<>(CommandType.PING, null))).isTrue();
        assertThat(options.mutate()).isNotSameAs(copy.mutate());
    }

    @Test
    void mutateShouldPreserveClientOptions() {

        Predicate<RedisCommand<?, ?, ?>> replayFilter = command -> true;
        Supplier<JsonParser> jsonParser = () -> null;
        MaintNotificationsConfig maintNotifications = MaintNotificationsConfig.disabled();
        boolean useHashIndexQueue = !ClientOptions.DEFAULT_USE_HASH_INDEX_QUEUE;

        ClusterClientOptions.Builder builder = ClusterClientOptions.builder();
        builder.replayFilter(replayFilter).jsonParser(jsonParser).maintNotificationsConfig(maintNotifications)
                .useHashIndexQueue(useHashIndexQueue);

        ClusterClientOptions copy = builder.build().mutate().build();

        assertThat(copy.getReplayFilter()).isSameAs(replayFilter);
        assertThat(copy.getJsonParser()).isSameAs(jsonParser);
        assertThat(copy.getMaintNotificationsConfig()).isSameAs(maintNotifications);
        assertThat(copy.isUseHashIndexedQueue()).isEqualTo(useHashIndexQueue);
    }

    @Test
    void builderFromClientOptionsShouldPreserveClientOptions() {

        Predicate<RedisCommand<?, ?, ?>> replayFilter = command -> true;
        Supplier<JsonParser> jsonParser = () -> null;
        MaintNotificationsConfig maintNotifications = MaintNotificationsConfig.disabled();
        ReadOnlyCommands.ReadOnlyPredicate readOnlyCommands = command -> false;
        boolean useHashIndexQueue = !ClientOptions.DEFAULT_USE_HASH_INDEX_QUEUE;

        ClientOptions options = ClientOptions.builder().replayFilter(replayFilter).jsonParser(jsonParser)
                .maintNotificationsConfig(maintNotifications).readOnlyCommands(readOnlyCommands)
                .useHashIndexQueue(useHashIndexQueue).build();

        ClusterClientOptions copy = ClusterClientOptions.builder(options).build();

        assertThat(copy.getReplayFilter()).isSameAs(replayFilter);
        assertThat(copy.getJsonParser()).isSameAs(jsonParser);
        assertThat(copy.getMaintNotificationsConfig()).isSameAs(maintNotifications);
        assertThat(copy.getReadOnlyCommands()).isSameAs(readOnlyCommands);
        assertThat(copy.isUseHashIndexedQueue()).isEqualTo(useHashIndexQueue);
    }

    @Test
    void builderFromDefaultClientOptionsShouldKeepClusterReadOnlyCommands() {

        ClusterClientOptions options = ClusterClientOptions.builder(ClientOptions.create()).build();

        assertThat(options.getReadOnlyCommands()).isSameAs(ClusterClientOptions.DEFAULT_READ_ONLY_COMMANDS);
    }

}
