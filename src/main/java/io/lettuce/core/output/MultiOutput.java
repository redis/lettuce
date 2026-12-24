/*
 * Copyright 2011-Present, Redis Ltd. and Contributors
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
package io.lettuce.core.output;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import io.lettuce.core.internal.ExceptionFactory;
import io.lettuce.core.TransactionResult;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.internal.LettuceAssert;
import io.lettuce.core.internal.LettuceFactories;
import io.lettuce.core.protocol.RedisCommand;

/**
 * Output of all commands within a MULTI block.
 *
 * @param <K> Key type.
 * @param <V> Value type.
 * @author Will Glozer
 * @author Mark Paluch
 * @author Jinsu Hong
 */
public class MultiOutput<K, V> extends CommandOutput<K, V, TransactionResult> {

    private final Queue<RedisCommand<K, V, ?>> queue;

    private List<Object> responses = new ArrayList<>();

    private Boolean discarded;

    private Integer multi;

    public MultiOutput(RedisCodec<K, V> codec) {
        super(codec, null);
        queue = LettuceFactories.newSpScQueue();
    }

    public void add(RedisCommand<K, V, ?> cmd) {
        queue.add(cmd);
    }

    public void cancel() {
        for (RedisCommand<K, V, ?> c : queue) {
            c.complete();
        }
    }

    /**
     * Complete all pending commands in this transaction exceptionally. If a command throws a runtime exception during
     * completion, continue with the remaining commands before rethrowing the first exception.
     *
     * @param throwable the failure cause, must not be {@code null}.
     * @throws IllegalArgumentException if {@code throwable} is {@code null}.
     * @throws RuntimeException if a command throws a runtime exception during completion.
     * @since 8.0
     */
    public void completeExceptionally(Throwable throwable) {

        LettuceAssert.notNull(throwable, "Throwable must not be null");

        RuntimeException failure = null;
        RedisCommand<K, V, ?> command;
        while ((command = queue.poll()) != null) {
            try {
                command.completeExceptionally(throwable);
            } catch (RuntimeException ex) {
                if (failure == null) {
                    failure = ex;
                }
            }
        }

        if (failure != null) {
            throw failure;
        }
    }

    @Override
    public void set(long integer) {
        RedisCommand<K, V, ?> command = queue.peek();
        if (command != null && command.getOutput() != null) {
            command.getOutput().set(integer);
        }
    }

    @Override
    public void setSingle(ByteBuffer bytes) {
        RedisCommand<K, V, ?> command = queue.peek();
        if (command != null && command.getOutput() != null) {
            command.getOutput().setSingle(bytes);
        }
    }

    @Override
    public void setBigNumber(ByteBuffer bytes) {
        RedisCommand<K, V, ?> command = queue.peek();
        if (command != null && command.getOutput() != null) {
            command.getOutput().setBigNumber(bytes);
        }
    }

    @Override
    public void set(double number) {
        RedisCommand<K, V, ?> command = queue.peek();
        if (command != null && command.getOutput() != null) {
            command.getOutput().set(number);
        }
    }

    @Override
    public void set(boolean value) {
        RedisCommand<K, V, ?> command = queue.peek();
        if (command != null && command.getOutput() != null) {
            command.getOutput().set(value);
        }
    }

    @Override
    public void set(ByteBuffer bytes) {

        if (multi == null && bytes == null) {
            discarded = true;
            return;
        }

        RedisCommand<K, V, ?> command = queue.peek();
        if (command != null && command.getOutput() != null) {
            command.getOutput().set(bytes);
        }
    }

    @Override
    public void multi(int count) {

        if (multi == null) {
            multi = count;
        }
        if (discarded == null) {
            discarded = count == -1;
        } else {
            if (!queue.isEmpty()) {
                queue.peek().getOutput().multi(count);
            }
        }
    }

    @Override
    public void setError(ByteBuffer error) {

        if (discarded == null || queue.isEmpty()) {
            super.setError(error);
            return;
        }

        queue.peek().getOutput().setError(error);
    }

    @Override
    public void setError(String error) {
        // client-side errors (timeout, cancellation) fail the whole transaction, not the command that is being decoded
        super.setError(error);
    }

    @Override
    public void multiArray(int count) {

        if (multi == null) {
            // the EXEC reply itself is decoded as an array, so the first multiArray is the transaction header
            multi(count);
            return;
        }

        CommandOutput<K, V, ?> output = currentOutput();
        if (output != null) {
            output.multiArray(count);
        }
    }

    @Override
    public void multiPush(int count) {

        CommandOutput<K, V, ?> output = currentOutput();
        if (output != null) {
            output.multiPush(count);
        }
    }

    @Override
    public void multiMap(int count) {

        CommandOutput<K, V, ?> output = currentOutput();
        if (output != null) {
            output.multiMap(count);
        }
    }

    @Override
    public void multiSet(int count) {

        CommandOutput<K, V, ?> output = currentOutput();
        if (output != null) {
            output.multiSet(count);
        }
    }

    private CommandOutput<K, V, ?> currentOutput() {
        RedisCommand<K, V, ?> command = queue.peek();
        return command != null ? command.getOutput() : null;
    }

    @Override
    public void complete(int depth) {

        if (queue.isEmpty()) {
            return;
        }

        if (depth >= 1) {
            RedisCommand<K, V, ?> cmd = queue.peek();
            cmd.getOutput().complete(depth - 1);
        }

        if (depth == 1) {
            RedisCommand<K, V, ?> cmd = queue.remove();
            CommandOutput<K, V, ?> o = cmd.getOutput();
            responses.add(!o.hasError() ? o.get() : ExceptionFactory.createExecutionException(o.getError()));
            cmd.complete();
        } else if (depth == 0 && !queue.isEmpty()) {
            for (RedisCommand<K, V, ?> cmd : queue) {
                cmd.complete();
            }
        }
    }

    @Override
    public TransactionResult get() {
        return new DefaultTransactionResult(discarded == null ? false : discarded, responses);
    }

}
