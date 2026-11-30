/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.scenario.sch;

import java.io.PrintStream;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.LongAdder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;

import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisCommandTimeoutException;
import io.lettuce.core.RedisFuture;
import io.lettuce.core.cluster.SlotHash;
import io.lettuce.core.cluster.models.partitions.RedisClusterNode;
import io.lettuce.core.codec.StringCodec;

/**
 * Helpers shared by the classes of the runner.
 */
final class Support {

    static final PrintStream out = System.out;

    static final ObjectMapper JSON = new ObjectMapper();

    private static final Map<Integer, String> probeKeyBySlot = new ConcurrentHashMap<>();

    private Support() {
    }

    /**
     * @return a key of the probes that hashes to the slot
     */
    static String probeKeyForSlot(int slot) {

        return probeKeyBySlot.computeIfAbsent(slot, s -> {
            for (int i = 0;; i++) {
                String key = "smig:probe:" + i;
                if (SlotHash.getSlot(key) == s) {
                    return key;
                }
            }
        });
    }

    static String abbreviate(String value, int length) {
        return value.length() > length ? value.substring(0, length) + "..." : value;
    }

    /**
     * @return first and last slot of every range in a comma-separated list of slots and {@code from-to} ranges
     */
    static int[] slotBounds(String slots) {

        String[] tokens = slots.split(",");
        int[] bounds = new int[tokens.length * 2];

        try {
            for (int i = 0; i < tokens.length; i++) {
                int dash = tokens[i].indexOf('-');
                bounds[2 * i] = Integer.parseInt(dash < 0 ? tokens[i].trim() : tokens[i].substring(0, dash).trim());
                bounds[2 * i + 1] = dash < 0 ? bounds[2 * i] : Integer.parseInt(tokens[i].substring(dash + 1).trim());
            }
        } catch (NumberFormatException e) {
            return new int[0];
        }

        return bounds;
    }

    static ArrayNode masters(List<RedisClusterNode> nodes) {

        ArrayNode masters = JSON.createArrayNode();
        for (RedisClusterNode node : nodes) {
            if (node.is(RedisClusterNode.NodeFlag.UPSTREAM) && !node.getSlots().isEmpty()) {
                masters.addObject().put("node", describe(node)).put("slots", node.getSlots().size());
            }
        }
        return masters;
    }

    static Outcome classify(Throwable e) {

        if (e instanceof RedisCommandTimeoutException) {
            return Outcome.TIMEOUT;
        }

        if (e instanceof RedisCommandExecutionException) {
            String message = String.valueOf(e.getMessage());
            return message.startsWith("MOVED") || message.startsWith("ASK") ? Outcome.REDIRECT_EXHAUSTED
                    : Outcome.COMMAND_ERROR;
        }

        return Outcome.CONNECTION_ERROR;
    }

    static ProbeResult await(RedisFuture<?> future, long awaitMillis) {

        try {
            future.get(awaitMillis, TimeUnit.MILLISECONDS);
            return ProbeResult.COMPLETED;
        } catch (ExecutionException e) {
            return e.getCause() instanceof RedisCommandTimeoutException ? ProbeResult.TIMED_OUT : ProbeResult.FAILED;
        } catch (TimeoutException e) {
            return ProbeResult.FAILED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ProbeResult.FAILED;
        }
    }

    static String describe(RedisClusterNode node) {
        return node.getUri().getHost() + ":" + node.getUri().getPort();
    }

    /**
     * @return the seconds rounded to milliseconds, for the trace
     */
    static double millis(double seconds) {
        return Math.round(seconds * 1000) / 1000.0;
    }

    /**
     * @return a push message as text, with its bulk strings decoded
     */
    static String render(Object value) {

        if (value instanceof ByteBuffer) {
            return StringCodec.UTF8.decodeKey(((ByteBuffer) value).duplicate());
        }

        if (value instanceof List) {
            StringBuilder text = new StringBuilder("[");
            for (Object element : (List<?>) value) {
                text.append(text.length() == 1 ? "" : ", ").append(render(element));
            }
            return text.append("]").toString();
        }

        return String.valueOf(value);
    }

    static String address(SocketAddress address) {

        if (address instanceof InetSocketAddress) {
            InetSocketAddress inet = (InetSocketAddress) address;
            return (inet.getAddress() != null ? inet.getAddress().getHostAddress() : inet.getHostString()) + ":"
                    + inet.getPort();
        }
        return String.valueOf(address);
    }

    static <E extends Enum<E>> long sum(Map<Phase, Map<E, LongAdder>> counters, E key, Phase... phases) {

        long total = 0;
        for (Phase value : phases) {
            total += counters.get(value).get(key).sum();
        }
        return total;
    }

    static <E extends Enum<E>> Map<Phase, Map<E, LongAdder>> counters(Class<E> type) {

        Map<Phase, Map<E, LongAdder>> byPhase = new EnumMap<>(Phase.class);

        for (Phase value : Phase.values()) {
            Map<E, LongAdder> counters = new EnumMap<>(type);
            for (E constant : type.getEnumConstants()) {
                counters.put(constant, new LongAdder());
            }
            byPhase.put(value, counters);
        }

        return byPhase;
    }

    static Thread startThread(String name, Runnable task) {

        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    static void sleep(long millis) {

        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

}
