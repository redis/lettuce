/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

import io.lettuce.core.protocol.CommandArgs;
import io.lettuce.core.protocol.ProtocolKeyword;

/**
 * A view of one command call: its type, its leading keyword and its arguments.
 *
 * @since 8.0
 */
public abstract class CommandInvocation {

    /**
     * Get the command type.
     *
     * @return the command type.
     */
    public abstract ProtocolKeyword getType();

    /**
     * Get the leading keyword of the call.
     *
     * @return the first argument if it is a keyword, {@code null} otherwise.
     */
    public abstract ProtocolKeyword getFirstKeyword();

    /**
     * Get the arguments of the call.
     *
     * @return the command arguments, can be {@code null}.
     */
    public abstract CommandArgs<?, ?> getArgs();

}
