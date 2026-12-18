/*
 * Copyright 2018-Present, Redis Ltd. and Contributors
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
package io.lettuce.core.tracing;

import java.net.SocketAddress;

import io.lettuce.core.RedisURI;

/**
 * Interface declaring methods to trace Redis commands. This interface contains declarations of basic required interfaces and
 * value objects to represent traces, spans and metadata in an dependency-agnostic manner.
 *
 * @author Mark Paluch
 * @author Daniel Albuquerque
 * @since 5.1
 * @see TracerProvider
 * @see TraceContextProvider
 */
public interface Tracing {

    /**
     * @return the {@link TracerProvider}.
     */
    TracerProvider getTracerProvider();

    /**
     * @return the {@link TraceContextProvider} supplying the initial {@link TraceContext} (i.e. if there is no active span).
     */
    TraceContextProvider initialTraceContextProvider();

    /**
     * Returns {@code true} if tracing is enabled.
     *
     * @return {@code true} if tracing is enabled.
     */
    boolean isEnabled();

    /**
     * Returns {@code true} if tags for {@link Tracer.Span}s should include the command arguments.
     *
     * @return {@code true} if tags for {@link Tracer.Span}s should include the command arguments.
     * @since 5.2
     */
    boolean includeCommandArgsInSpanTags();

    /**
     * Create an {@link Endpoint} given {@link SocketAddress}.
     *
     * @param socketAddress the remote address.
     * @return the {@link Endpoint} for {@link SocketAddress}.
     */
    Endpoint createEndpoint(SocketAddress socketAddress);

    /**
     * Create an {@link Endpoint} given {@link SocketAddress}, the {@link RedisURI} that was used to create the connection and
     * the username used to authenticate the connection. Implementations can use these to report connection details such as the
     * database number, the username and the URI itself. Implementations should not resolve credentials from the
     * {@link RedisURI}. The endpoint is created when the connection is established, and again if the RESP2 fallback of the
     * handshake authenticates with another username. It should not perform blocking calls. The default implementation delegates
     * to {@link #createEndpoint(SocketAddress)}.
     *
     * @param socketAddress the remote address.
     * @param redisURI the {@link RedisURI} used to create the connection, must not be {@code null}.
     * @param username the username used to authenticate the connection during the handshake, can be {@code null}.
     * @return the {@link Endpoint} for {@link SocketAddress} and {@link RedisURI}.
     * @since 8.0
     */
    default Endpoint createEndpoint(SocketAddress socketAddress, RedisURI redisURI, String username) {
        return createEndpoint(socketAddress);
    }

    /**
     * Returns a {@link TracerProvider} that is disabled.
     *
     * @return a disabled {@link TracerProvider}.
     */
    static Tracing disabled() {
        return NoOpTracing.INSTANCE;
    }

    /**
     * Value object interface to represent an endpoint. Used by {@link Tracer.Span}.
     *
     * @since 5.1
     */
    interface Endpoint {
    }

}
