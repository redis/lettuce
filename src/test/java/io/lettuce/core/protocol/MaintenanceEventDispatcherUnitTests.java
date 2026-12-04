/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.protocol;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.MaintNotificationsConfig;
import io.lettuce.core.RedisChannelWriter;
import io.lettuce.core.api.push.PushListener;
import io.lettuce.core.api.push.PushMessage;
import io.lettuce.core.codec.StringCodec;

/**
 * Unit tests for {@link MaintenanceEventDispatcher}.
 */
@Tag(UNIT_TEST)
class MaintenanceEventDispatcherUnitTests {

    private final MaintenanceEventDispatcher dispatcher = new MaintenanceEventDispatcher();

    private final MaintenanceAwareComponent first = mock(MaintenanceAwareComponent.class);

    private final MaintenanceAwareComponent second = mock(MaintenanceAwareComponent.class);

    @Test
    void shouldRegisterWithPushHandlerWhenEnabled() {

        PushHandler pushHandler = pushHandler();

        MaintenanceEventDispatcher created = MaintenanceEventDispatcher.create(options(MaintNotificationsConfig.enabled()),
                pushHandler);

        assertThat(pushHandler.getPushListeners()).containsExactly(created);
    }

    @Test
    void shouldNotCreateDispatcherWhenDisabled() {

        PushHandler pushHandler = pushHandler();

        assertThat(MaintenanceEventDispatcher.create(options(MaintNotificationsConfig.disabled()), pushHandler)).isNull();
        assertThat(pushHandler.getPushListeners()).isEmpty();
    }

    @Test
    void shouldAddMaintenanceAwareWriterOnly() {

        MaintenanceAwareExpiryWriter aware = mock(MaintenanceAwareExpiryWriter.class);

        MaintenanceEventDispatcher.addListener(dispatcher, mock(RedisChannelWriter.class));
        MaintenanceEventDispatcher.addListener(dispatcher, aware);
        MaintenanceEventDispatcher.addListener(null, aware);

        dispatcher.onPushMessage(push("MIGRATED", 1L, bytes("1")));

        verify(aware).onMigrateCompleted("1");
    }

    @Test
    void shouldNotifyAllListenersInRegistrationOrder() {

        dispatcher.addListener(first);
        dispatcher.addListener(second);

        dispatcher.onPushMessage(push("SMIGRATING", 1L, bytes("1,5-7")));

        verify(first).onSlotMigrateStarted("[1, 5-7]");
        verify(second).onSlotMigrateStarted("[1, 5-7]");
    }

    @Test
    void shouldAddListenerOnce() {

        dispatcher.addListener(first);
        dispatcher.addListener(first);

        dispatcher.onPushMessage(push("MIGRATED", 1L, bytes("1")));

        verify(first, times(1)).onMigrateCompleted("1");
    }

    @Test
    void shouldNotNotifyRemovedListener() {

        dispatcher.addListener(first);
        dispatcher.removeListener(first);

        dispatcher.onPushMessage(push("MIGRATED", 1L, bytes("1")));

        verifyNoInteractions(first);
    }

    @Test
    void shouldNotifyRemainingListenersWhenOneFails() {

        doThrow(new IllegalStateException("failed")).when(first).onFailoverStarted(any());
        dispatcher.addListener(first);
        dispatcher.addListener(second);

        dispatcher.onPushMessage(push("FAILING_OVER", 1L, 15L, bytes("1")));

        verify(second).onFailoverStarted("1");
    }

    @Test
    void shouldNotifyListenersOfMoving() {

        dispatcher.addListener(first);
        dispatcher.addListener(second);

        dispatcher.onPushMessage(push("MOVING", 1L, 15L, bytes("127.0.0.1:6380")));

        InetSocketAddress endpoint = new InetSocketAddress("127.0.0.1", 6380);
        verify(first).onMoving(Duration.ofSeconds(15), endpoint);
        verify(second).onMoving(Duration.ofSeconds(15), endpoint);
        verify(first, never()).onRebindStarted(Duration.ofSeconds(15), endpoint);
    }

    @Test
    void shouldReportRebindStepsToListeners() {

        InetSocketAddress endpoint = new InetSocketAddress("127.0.0.1", 6380);
        dispatcher.addListener(first);

        dispatcher.rebindStarted(Duration.ofSeconds(15), endpoint);
        dispatcher.rebindCompleted();

        verify(first).onRebindStarted(Duration.ofSeconds(15), endpoint);
        verify(first).onRebindCompleted();
    }

    @Test
    void shouldIgnoreOtherPushMessages() {

        dispatcher.addListener(first);

        dispatcher.onPushMessage(push("message", bytes("channel"), bytes("payload")));

        verify(first, never()).onMigrateStarted(any());
        verifyNoInteractions(first);
    }

    private static ClientOptions options(MaintNotificationsConfig config) {
        return ClientOptions.builder().maintNotificationsConfig(config).build();
    }

    private static PushHandler pushHandler() {

        PushHandler pushHandler = mock(PushHandler.class);
        List<PushListener> pushListeners = new ArrayList<>();
        when(pushHandler.getPushListeners()).thenReturn(pushListeners);
        doAnswer(invocation -> pushListeners.add(invocation.getArgument(0))).when(pushHandler).addListener(any());
        return pushHandler;
    }

    private static PushMessage push(String type, Object... content) {

        List<Object> all = new ArrayList<>();
        all.add(type);
        all.addAll(Arrays.asList(content));

        PushMessage message = mock(PushMessage.class);
        when(message.getType()).thenReturn(type);
        when(message.getContent()).thenReturn(all);
        return message;
    }

    private static Object bytes(String value) {
        return StringCodec.UTF8.encodeKey(value);
    }

}
