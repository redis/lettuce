/*
 * Copyright (c) 2026-Present, Redis Ltd.
 * All rights reserved.
 *
 * SPDX-License-Identifier: MIT
 */
package io.lettuce.core.tracing;

import static io.lettuce.TestTags.UNIT_TEST;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import io.lettuce.core.CredentialsProvider;
import io.lettuce.core.RedisCredentials;
import io.lettuce.core.RedisCredentialsProvider;
import io.lettuce.core.RedisURI;
import io.netty.channel.unix.DomainSocketAddress;
import reactor.core.publisher.Mono;

/**
 * Unit tests for {@link RedisUriDetails}.
 */
@Tag(UNIT_TEST)
class RedisUriDetailsUnitTests {

    @Test
    void shouldReturnNullWithoutRedisUri() {
        assertThat(RedisUriDetails.from(null, null, null)).isNull();
    }

    @Test
    void shouldRenderUnixSocketWithoutCredentials() {

        RedisURI redisURI = RedisURI.Builder.socket("/tmp/redis.sock").withDatabase(2).withAuthentication("alice", "secret")
                .build();

        RedisUriDetails details = RedisUriDetails.from(redisURI, null, "alice");

        assertThat(details.getDatabase()).isEqualTo("2");
        assertThat(details.getUsername()).isEqualTo("alice");
        assertThat(details.getUrl()).isEqualTo("redis-socket:///tmp/redis.sock?database=2");
    }

    @Test
    void shouldRenderSentinelWithoutCredentials() {

        RedisURI redisURI = RedisURI.Builder.sentinel("host1", 26379, "mymaster").withSentinel("host2", 26380)
                .withPassword("secret".toCharArray()).withDatabase(1).build();

        RedisUriDetails details = RedisUriDetails.from(redisURI, null, null);

        assertThat(details.getDatabase()).isEqualTo("1");
        assertThat(details.getUsername()).isNull();
        assertThat(details.getUrl()).isEqualTo("redis-sentinel://host1,host2:26380/1?sentinelMasterId=mymaster");
    }

    @Test
    void shouldIgnoreEmptyUsername() {

        RedisURI redisURI = RedisURI.create("redis://localhost");

        assertThat(RedisUriDetails.from(redisURI, null, null).getUsername()).isNull();
        assertThat(RedisUriDetails.from(redisURI, null, "").getUsername()).isNull();
    }

    @Test
    @SuppressWarnings("deprecation")
    void shouldNotResolveCredentials() {

        AtomicInteger calls = new AtomicInteger();

        CredentialsProvider.ImmediateCredentialsProvider immediate = new CredentialsProvider.ImmediateCredentialsProvider() {

            @Override
            public RedisCredentials resolveCredentialsNow() {
                calls.incrementAndGet();
                return RedisCredentials.just("bob", "secret");
            }

            @Override
            public CompletionStage<RedisCredentials> resolveCredentialsAsync() {
                calls.incrementAndGet();
                return CompletableFuture.completedFuture(RedisCredentials.just("bob", "secret"));
            }

        };
        CredentialsProvider async = () -> {
            calls.incrementAndGet();
            return CompletableFuture.completedFuture(RedisCredentials.just("bob", "secret"));
        };
        RedisCredentialsProvider reactive = () -> Mono.fromCallable(() -> {
            calls.incrementAndGet();
            return RedisCredentials.just("bob", "secret");
        });

        assertThat(RedisUriDetails
                .from(RedisURI.builder().withHost("localhost").withAuthentication(immediate).build(), null, "alice")
                .getUsername()).isEqualTo("alice");
        assertThat(RedisUriDetails.from(RedisURI.builder().withHost("localhost").withAuthentication(async).build(), null, null)
                .getUsername()).isNull();
        assertThat(RedisUriDetails
                .from(RedisURI.builder().withHost("localhost").withAuthentication(reactive).build(), null, null).getUsername())
                        .isNull();
        assertThat(calls).hasValue(0);
    }

    @Test
    void shouldRenderRemoteAddressOfClusterNode() {

        RedisURI seed = RedisURI.Builder.redis("seed", 7000).withSsl(true).withAuthentication("alice", "secret")
                .withClientName("my-client").build();

        RedisUriDetails details = RedisUriDetails.from(seed, InetSocketAddress.createUnresolved("10.0.0.5", 7002), "alice");

        assertThat(details.getUsername()).isEqualTo("alice");
        assertThat(details.getUrl()).isEqualTo("rediss://10.0.0.5:7002?clientName=my-client");
    }

    @Test
    void shouldRenderRemoteAddressInsteadOfUnixSocket() {

        RedisURI redisURI = RedisURI.Builder.socket("/tmp/redis.sock").withDatabase(2).build();

        assertThat(RedisUriDetails.from(redisURI, InetSocketAddress.createUnresolved("10.0.0.5", 6379), null).getUrl())
                .isEqualTo("redis://10.0.0.5/2");
        assertThat(RedisUriDetails.from(redisURI, new DomainSocketAddress("/tmp/redis.sock"), null).getUrl())
                .isEqualTo("redis-socket:///tmp/redis.sock?database=2");
    }

    @Test
    void shouldRenderRemoteAddressInsteadOfSentinels() {

        RedisURI redisURI = RedisURI.Builder.sentinel("host1", 26379, "mymaster").withSentinel("host2", 26380).withDatabase(1)
                .build();

        assertThat(RedisUriDetails.from(redisURI, InetSocketAddress.createUnresolved("10.0.0.5", 6380), null).getUrl())
                .isEqualTo("redis://10.0.0.5:6380/1");
    }

    @Test
    void shouldRenderIpv6RemoteAddress() {

        RedisURI redisURI = RedisURI.Builder.redis("localhost").withAuthentication("alice", "secret").build();

        assertThat(RedisUriDetails.from(redisURI, InetSocketAddress.createUnresolved("::1", 7000), null).getUrl())
                .isEqualTo("redis://[::1]:7000");
        assertThat(RedisUriDetails.from(redisURI, InetSocketAddress.createUnresolved("fe80::1%eth0", 7000), null).getUrl())
                .isEqualTo("redis://[fe80::1%25eth0]:7000");
    }

}
