/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.test.server.mock;

import java.nio.charset.StandardCharsets;

/**
 * Builds RESP3 text for {@link MockRedisServer}.
 */
public final class Resp {

    public static final String OK = "+OK\r\n";

    public static final String NULL = "_\r\n";

    private Resp() {
    }

    public static String bulk(String value) {
        return "$" + value.getBytes(StandardCharsets.UTF_8).length + "\r\n" + value + "\r\n";
    }

    public static String integer(long value) {
        return ":" + value + "\r\n";
    }

    /**
     * Build an array from RESP3 frames, e.g. {@code array(bulk("a"), integer(1))}.
     */
    public static String array(String... frames) {
        return "*" + frames.length + "\r\n" + String.join("", frames);
    }

    /**
     * Build a push message. {@link Number} elements become integers, everything else bulk strings.
     */
    public static String push(Object... elements) {

        StringBuilder resp = new StringBuilder(">").append(elements.length).append("\r\n");
        for (Object element : elements) {
            resp.append(element instanceof Number ? integer(((Number) element).longValue()) : bulk(String.valueOf(element)));
        }
        return resp.toString();
    }

}
