/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

import io.lettuce.core.internal.LettuceAssert;
import io.lettuce.core.protocol.CommandArgs;
import io.lettuce.core.protocol.ProtocolKeyword;

/**
 * Default {@link CommandInvocation} that holds the type, the leading keyword and the arguments of one call.
 */
class CommandInvocationImpl extends CommandInvocation {

    private final ProtocolKeyword type;

    private final ProtocolKeyword firstKeyword;

    private final CommandArgs<?, ?> args;

    /**
     * Create a new view.
     *
     * @param type the command type, must not be {@code null}.
     * @param firstKeyword the first argument if it is a keyword, {@code null} otherwise.
     * @param args the command arguments, can be {@code null}.
     */
    CommandInvocationImpl(ProtocolKeyword type, ProtocolKeyword firstKeyword, CommandArgs<?, ?> args) {

        LettuceAssert.notNull(type, "Command type must not be null");

        this.type = type;
        this.firstKeyword = firstKeyword;
        this.args = args;
    }

    @Override
    public ProtocolKeyword getType() {
        return type;
    }

    @Override
    public ProtocolKeyword getFirstKeyword() {
        return firstKeyword;
    }

    @Override
    public CommandArgs<?, ?> getArgs() {
        return args;
    }

}
