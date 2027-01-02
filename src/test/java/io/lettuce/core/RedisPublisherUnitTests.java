package io.lettuce.core;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Subscriber;

import io.lettuce.core.api.StatefulConnection;
import io.lettuce.core.codec.StringCodec;
import io.lettuce.core.output.StatusOutput;
import io.lettuce.core.protocol.Command;
import io.lettuce.core.protocol.CommandType;
import io.netty.util.concurrent.ImmediateEventExecutor;

/**
 * Unit tests for {@link RedisPublisher}.
 */
@Tag(UNIT_TEST)
class RedisPublisherUnitTests {

    @Test
    void shouldSignalErrorWhenStateChangesConcurrently() {

        Command<String, String, String> command = new Command<>(CommandType.EVALSHA, new StatusOutput<>(StringCodec.UTF8),
                null);

        // Simulates the subscribing thread flipping DEMAND -> READING right before the error's CAS to COMPLETED.
        RedisPublisher.RedisSubscription<String> subscription = new RedisPublisher.RedisSubscription<String>(
                mock(StatefulConnection.class), command, false, ImmediateEventExecutor.INSTANCE) {

            private boolean raced;

            @Override
            boolean changeState(RedisPublisher.State oldState, RedisPublisher.State newState) {

                if (!raced && oldState == RedisPublisher.State.DEMAND && newState == RedisPublisher.State.COMPLETED) {
                    raced = true;
                    super.changeState(RedisPublisher.State.DEMAND, RedisPublisher.State.READING);
                }
                return super.changeState(oldState, newState);
            }

        };

        Subscriber<String> subscriber = mock(Subscriber.class);
        subscription.subscribe(subscriber);
        subscription.changeState(RedisPublisher.State.NO_DEMAND, RedisPublisher.State.DEMAND);

        RedisCommandExecutionException error = new RedisCommandExecutionException("NOSCRIPT No matching script");
        subscription.onError(error);

        verify(subscriber).onSubscribe(any());
        verify(subscriber).onError(error);
        verifyNoMoreInteractions(subscriber);
    }

    @Test
    void shouldNotStallWhenDemandArrivesWhileLeavingReading() {

        Command<String, String, String> command = new Command<>(CommandType.EVALSHA, new StatusOutput<>(StringCodec.UTF8),
                null);

        // Simulates another thread requesting more right before the reader's CAS from READING to NO_DEMAND.
        RedisPublisher.RedisSubscription<String> subscription = new RedisPublisher.RedisSubscription<String>(
                mock(StatefulConnection.class), command, false, ImmediateEventExecutor.INSTANCE) {

            private boolean raced;

            @Override
            boolean changeState(RedisPublisher.State oldState, RedisPublisher.State newState) {

                if (!raced && oldState == RedisPublisher.State.READING && newState == RedisPublisher.State.NO_DEMAND) {
                    raced = true;
                    request(1);
                }
                return super.changeState(oldState, newState);
            }

        };

        Subscriber<String> subscriber = mock(Subscriber.class);
        subscription.subscribe(subscriber);
        subscription.onNext("a");

        subscription.request(1);
        subscription.onNext("b");

        verify(subscriber).onSubscribe(any());
        verify(subscriber).onNext("a");
        verify(subscriber).onNext("b");
        verifyNoMoreInteractions(subscriber);
    }

    @Test
    void shouldCompleteWhenAllDataReadArrivesWithoutDemand() {

        Command<String, String, String> command = new Command<>(CommandType.EVALSHA, new StatusOutput<>(StringCodec.UTF8),
                null);

        RedisPublisher.RedisSubscription<String> subscription = new RedisPublisher.RedisSubscription<String>(
                mock(StatefulConnection.class), command, false, ImmediateEventExecutor.INSTANCE);

        Subscriber<String> subscriber = mock(Subscriber.class);
        subscription.subscribe(subscriber);
        subscription.onNext("a");
        subscription.request(1);

        subscription.onAllDataRead();

        verify(subscriber).onSubscribe(any());
        verify(subscriber).onNext("a");
        verify(subscriber).onComplete();
        verifyNoMoreInteractions(subscriber);
    }

    @Test
    void shouldCompleteWhenAllDataReadArrivesWhileReading() {

        Command<String, String, String> command = new Command<>(CommandType.EVALSHA, new StatusOutput<>(StringCodec.UTF8),
                null);

        AtomicBoolean armed = new AtomicBoolean();

        // Simulates the event loop being preempted right before its DEMAND -> READING CAS while the requesting thread takes
        // over as reader; the event loop then signals all data read while the requesting thread is still READING.
        RedisPublisher.RedisSubscription<String> subscription = new RedisPublisher.RedisSubscription<String>(
                mock(StatefulConnection.class), command, false, ImmediateEventExecutor.INSTANCE) {

            private boolean eventLoopCasPending;

            private boolean eventLoopCasResult;

            @Override
            boolean changeState(RedisPublisher.State oldState, RedisPublisher.State newState) {

                if (armed.get() && oldState == RedisPublisher.State.DEMAND && newState == RedisPublisher.State.READING) {
                    armed.set(false);
                    eventLoopCasPending = true;
                    request(1);
                    return eventLoopCasResult;
                }

                if (eventLoopCasPending && oldState == RedisPublisher.State.READING
                        && newState == RedisPublisher.State.NO_DEMAND) {
                    eventLoopCasPending = false;
                    eventLoopCasResult = super.changeState(RedisPublisher.State.DEMAND, RedisPublisher.State.READING);
                    onAllDataRead();
                }
                return super.changeState(oldState, newState);
            }

        };

        Subscriber<String> subscriber = mock(Subscriber.class);
        subscription.subscribe(subscriber);
        subscription.request(1);
        subscription.onNext("a");
        armed.set(true);

        subscription.onNext("b");

        verify(subscriber).onSubscribe(any());
        verify(subscriber).onNext("a");
        verify(subscriber).onNext("b");
        verify(subscriber).onComplete();
        verifyNoMoreInteractions(subscriber);
    }

}
