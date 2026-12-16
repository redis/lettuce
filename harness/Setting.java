/*
 * Copyright 2011-Present, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.protocol;

import brave.handler.MutableSpan;
import brave.handler.SpanHandler;
import io.lettuce.core.RedisClient;
import io.lettuce.core.event.DefaultEventPublisherOptions;
import io.lettuce.core.metrics.CommandLatencyRecorder;
import io.lettuce.core.resource.ClientResources;
import io.lettuce.core.resource.DefaultClientResources;
import io.lettuce.core.tracing.BraveTracing;
import io.lettuce.core.tracing.Tracing;

/**
 * The client resources {@link CommandPathBenchmark} and {@link LocalhostCommandBenchmark} run with. JMH runs every constant, as its own benchmark; the gate runs
 * only {@link #OFF} on main and every constant on the feature branch, and compares each constant with {@link #OFF}.
 * <p>
 * A constant may only use API that both main and the feature branch have, because both build this file.
 */
public enum Setting {

    /**
     * Nothing observes the command: no tracing, no metrics, no latency collector.
     */
    OFF {

        @Override
        ClientResources create() {
            return EmptyClientResources.INSTANCE;
        }

        @Override
        ClientResources createForClient() {
            return quiet().build();
        }

    },

    /**
     * Brave tracing, with a span handler that drops every finished span, so only Lettuce's side of tracing is measured.
     */
    TRACING {

        private final DroppingSpanHandler spans = new DroppingSpanHandler();

        @Override
        ClientResources create() {

            Tracing tracing = BraveTracing.create(brave.Tracing.newBuilder().addSpanHandler(spans).build());

            return new EmptyClientResources() {

                @Override
                public Tracing tracing() {
                    return tracing;
                }

            };
        }

        @Override
        ClientResources createForClient() {
            return quiet().tracing(BraveTracing.create(brave.Tracing.newBuilder().addSpanHandler(spans).build())).build();
        }

        @Override
        void verify() throws InterruptedException {
            // the span may finish on the I/O thread just after the command's caller has its reply
            for (int i = 0; i < 100 && spans.ended == 0; i++) {
                Thread.sleep(10);
            }
            if (spans.ended == 0) {
                throw new IllegalStateException("TRACING: the command finished no span");
            }
        }

    };

    /**
     * @return the client resources of this setting for the in-memory {@link CommandPathBenchmark}.
     */
    abstract ClientResources create();

    /**
     * @return the client resources of this setting for a real {@link RedisClient}; shut them down after use.
     */
    abstract ClientResources createForClient();

    /**
     * Default client resources without the built-in latency collector and its events, as {@link #OFF} means.
     */
    static DefaultClientResources.Builder quiet() {
        return DefaultClientResources.builder().commandLatencyRecorder(CommandLatencyRecorder.disabled())
                .commandLatencyPublisherOptions(DefaultEventPublisherOptions.disabled());
    }

    /**
     * Fail if one command, already run on the resources of {@link #create()}, did not do what this setting turns on.
     */
    void verify() throws InterruptedException {
    }

    /**
     * Counts finished spans and drops them.
     */
    static class DroppingSpanHandler extends SpanHandler {

        // volatile: with a real client the I/O thread finishes the spans, the benchmark thread checks them
        volatile long ended;

        @Override
        public boolean end(brave.propagation.TraceContext context, MutableSpan span, Cause cause) {
            ended++;
            return false;
        }

    }

}
