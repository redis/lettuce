/*
 * Copyright (c) 2026-Present, Redis Ltd.
 * All rights reserved.
 *
 * SPDX-License-Identifier: MIT
 */
package io.lettuce.core.tracing;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

import io.lettuce.core.RedisURI;
import io.lettuce.core.internal.LettuceStrings;

/**
 * Connection details derived from a {@link RedisURI} to be attached to traces. Instances are created with the tracing endpoint
 * of a connection.
 *
 * @since 8.0
 */
final class RedisUriDetails {

    private final String database;

    private final String username;

    private final String url;

    private RedisUriDetails(String database, String username, String url) {
        this.database = database;
        this.username = username;
        this.url = url;
    }

    /**
     * Create {@link RedisUriDetails} from a {@link RedisURI}, the remote address of the connection and the username used to
     * authenticate the connection. If the remote address is an {@link InetSocketAddress}, the URI is rendered with its host and
     * port. The credentials provider of the {@link RedisURI} is not used.
     *
     * @param redisURI the {@link RedisURI}, can be {@code null}.
     * @param remoteAddress the remote address of the connection, can be {@code null}.
     * @param username the username used to authenticate the connection, can be {@code null}.
     * @return the {@link RedisUriDetails} or {@code null} if {@code redisURI} is {@code null}.
     */
    static RedisUriDetails from(RedisURI redisURI, SocketAddress remoteAddress, String username) {

        if (redisURI == null) {
            return null;
        }

        return new RedisUriDetails(Integer.toString(redisURI.getDatabase()), LettuceStrings.isEmpty(username) ? null : username,
                getUrl(redisURI, remoteAddress));
    }

    /**
     * @return the database number.
     */
    String getDatabase() {
        return database;
    }

    /**
     * @return the username used to authenticate the connection or {@code null}.
     */
    String getUsername() {
        return username;
    }

    /**
     * @return the URI without credentials or {@code null} if the URI cannot be rendered.
     */
    String getUrl() {
        return url;
    }

    private static String getUrl(RedisURI redisURI, SocketAddress remoteAddress) {

        String host = null;
        String uri;
        try {
            if (remoteAddress instanceof InetSocketAddress) {

                // the URI can point to a cluster seed node, Sentinel or Unix domain socket, report the connected node
                InetSocketAddress address = (InetSocketAddress) remoteAddress;
                host = address.getHostString();

                RedisURI nodeUri = RedisURI.builder(redisURI).withHost(host).withPort(address.getPort()).build();
                nodeUri.setSocket(null);
                uri = nodeUri.toURI().toString();
            } else {
                uri = redisURI.toURI().toString();
            }
        } catch (RuntimeException e) {
            return null;
        }

        // toURI() renders a credentials provider placeholder as user info, remove the user info part
        int authorityStart = uri.indexOf("://");
        if (authorityStart == -1) {
            return uri;
        }
        authorityStart += 3;

        int authorityEnd = uri.length();
        for (char delimiter : new char[] { '/', '?' }) {
            int index = uri.indexOf(delimiter, authorityStart);
            if (index != -1 && index < authorityEnd) {
                authorityEnd = index;
            }
        }

        int userInfoEnd = uri.lastIndexOf('@', authorityEnd - 1);
        if (userInfoEnd >= authorityStart) {
            uri = uri.substring(0, authorityStart) + uri.substring(userInfoEnd + 1);
        }

        if (host != null && host.indexOf(':') != -1) {

            // toURI() encodes the colons of an IPv6 address, use the bracketed form instead
            String encodedHost = host.replace("%", "%25").replace(":", "%3A");
            if (uri.startsWith(encodedHost, authorityStart)) {
                uri = uri.substring(0, authorityStart) + "[" + host.replace("%", "%25") + "]"
                        + uri.substring(authorityStart + encodedHost.length());
            }
        }

        return uri;
    }

}
