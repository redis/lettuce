/*
 * Copyright 2020-Present, Redis Ltd. and Contributors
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

package io.lettuce.core.api.coroutines

import io.lettuce.core.*
import io.lettuce.core.XReadArgs.StreamOffset
import io.lettuce.core.models.stream.ClaimedMessages
import io.lettuce.core.models.stream.PendingMessage
import io.lettuce.core.models.stream.PendingMessages
import io.lettuce.core.models.stream.StreamEntryDeletionResult
import kotlinx.coroutines.flow.Flow

/**
 * Coroutine executed commands for Streams.
 *
 * @param <K> Key type.
 * @param <V> Value type.
 * @author Mikhael Sokolov
 * @since 5.1
 */
@ExperimentalLettuceCoroutinesApi
interface RedisStreamCoroutinesCommands<K : Any, V : Any> {

    /**
     * Acknowledge one or more messages as processed.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param messageIds message Id's to acknowledge.
     * @return simple-reply the length of acknowledged messages.
     */
    suspend fun xack(key: K, group: K, vararg messageIds: String): Long?

    /**
     * Negatively acknowledge a single pending message in a consumer group, making it immediately available for reconsumption
     * by other consumers (using `XREADGROUP CLAIM`). Depending on the [XNackMode], the delivery counter is adjusted to
     * reflect the reason for the NACK.
     *
     * NACKing a single message is expected to be the dominant case; this overload avoids the array allocation incurred by the
     * vararg variant.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param mode the nacking mode.
     * @param messageId message Id to negatively acknowledge.
     * @return the number of messages successfully NACKed.
     * @since 7.6
     */
    suspend fun xnack(key: K, group: K, mode: XNackMode, messageId: String): Long?

    /**
     * Negatively acknowledge one or more pending messages in a consumer group, making them immediately available for
     * reconsumption by other consumers (using `XREADGROUP CLAIM`). Depending on the [XNackMode], the delivery counter is
     * adjusted to reflect the reason for the NACK.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param mode the nacking mode.
     * @param messageIds message Id's to negatively acknowledge.
     * @return the number of messages successfully NACKed.
     * @since 7.6
     */
    suspend fun xnack(key: K, group: K, mode: XNackMode, vararg messageIds: String): Long?

    /**
     * Append a message to the stream `key`.
     *
     * @param key the stream key.
     * @param body message body.
     * @return simple-reply the message Id.
     */
    suspend fun xadd(key: K, body: Map<K, V>): String?

    /**
     * Append a message to the stream `key`.
     *
     * @param key the stream key.
     * @param args
     * @param body message body.
     * @return simple-reply the message Id.
     */
    suspend fun xadd(key: K, args: XAddArgs, body: Map<K, V>): String?

    /**
     * Append a message to the stream `key`.
     *
     * @param key the stream key.
     * @param keysAndValues message body.
     * @return simple-reply the message Id.
     */
    suspend fun xadd(key: K, vararg keysAndValues: Any): String?

    /**
     * Append a message to the stream `key`.
     *
     * @param key the stream key.
     * @param args
     * @param keysAndValues message body.
     * @return simple-reply the message Id.
     */
    suspend fun xadd(key: K, args: XAddArgs, vararg keysAndValues: Any): String?

    /**
     * Gets ownership of one or multiple messages in the Pending Entries List of a given stream consumer group.
     *
     * @param key the stream key.
     * @param args
     * @return simple-reply the claimed stream messages.
     * @since 6.1
     */
    suspend fun xautoclaim(key: K, args: XAutoClaimArgs<K>): ClaimedMessages<K, V>?

    /**
     * Configure idempotency parameters for a stream.
     *
     * @param key the stream key.
     * @param args configuration arguments.
     * @return simple-reply OK.
     * @since 7.3
     */
    suspend fun xcfgset(key: K, args: XCfgSetArgs): String?

    /**
     * Gets ownership of one or multiple messages in the Pending Entries List of a given stream consumer group.
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @param minIdleTime
     * @param messageIds message Id's to claim.
     * @return simple-reply the [StreamMessage].
     */
    fun xclaim(key: K, consumer: Consumer<K>, minIdleTime: Long, vararg messageIds: String): Flow<StreamMessage<K, V>>

    /**
     * Gets ownership of one or multiple messages in the Pending Entries List of a given stream consumer group.
     * <p>
     * Note that setting the `JUSTID` flag (calling this method with [XClaimArgs#justid]) suppresses the message
     * bode and [StreamMessage#getBody] is `null`.
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @param args
     * @param messageIds message Id's to claim.
     * @return simple-reply the [StreamMessage].
     */
    fun xclaim(key: K, consumer: Consumer<K>, args: XClaimArgs, vararg messageIds: String): Flow<StreamMessage<K, V>>

    /**
     * Removes the specified entries from the stream. Returns the number of items deleted, that may be different from the number
     * of IDs passed in case certain IDs do not exist.
     *
     * @param key the stream key.
     * @param messageIds stream message Id's.
     * @return simple-reply number of removed entries.
     */
    suspend fun xdel(key: K, vararg messageIds: String): Long?

    /**
     * Acknowledge and delete one or multiple messages for a consumer group.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param messageIds message Ids to acknowledge and delete.
     * @return simple-reply an array of deletion results, one per message id.
     * @since 7.7
     */
    fun xackdel(key: K, group: K, vararg messageIds: String): Flow<StreamEntryDeletionResult>

    /**
     * Acknowledge and delete one or multiple messages for a consumer group applying the given deletion policy.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param policy the deletion policy to apply.
     * @param messageIds message Ids to acknowledge and delete.
     * @return simple-reply an array of deletion results, one per message id.
     * @since 7.7
     */
    fun xackdel(key: K, group: K, policy: StreamDeletionPolicy, vararg messageIds: String): Flow<StreamEntryDeletionResult>

    /**
     * Removes the specified entries from the stream.
     *
     * @param key the stream key.
     * @param messageIds stream entry IDs to delete.
     * @return simple-reply an array of deletion results, one per message id.
     * @since 7.7
     */
    fun xdelex(key: K, vararg messageIds: String): Flow<StreamEntryDeletionResult>

    /**
     * Removes the specified entries from the stream applying the given deletion policy.
     *
     * @param key the stream key.
     * @param policy the deletion policy to apply.
     * @param messageIds stream entry IDs to delete.
     * @return simple-reply an array of deletion results, one per message id.
     * @since 7.7
     */
    fun xdelex(key: K, policy: StreamDeletionPolicy, vararg messageIds: String): Flow<StreamEntryDeletionResult>

    /**
     * Create a consumer group.
     *
     * @param streamOffset name of the stream containing the offset to set.
     * @param group name of the consumer group.
     * @return simple-reply `true` if successful.
     */
    suspend fun xgroupCreate(streamOffset: StreamOffset<K>, group: K): String?

    /**
     * Create a consumer group.
     *
     * @param streamOffset name of the stream containing the offset to set.
     * @param group name of the consumer group.
     * @param args
     * @return simple-reply `true` if successful.
     * @since 5.2
     */
    suspend fun xgroupCreate(streamOffset: StreamOffset<K>, group: K, args: XGroupCreateArgs): String?

    /**
     * Create a consumer from a consumer group.
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @return simple-reply `true` if successful.
     * @since 6.1
     */
    suspend fun xgroupCreateconsumer(key: K, consumer: Consumer<K>): Boolean?

    /**
     * Delete a consumer from a consumer group.
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @return Long integer-reply number of pending messages.
     */
    suspend fun xgroupDelconsumer(key: K, consumer: Consumer<K>): Long?

    /**
     * Destroy a consumer group.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @return simple-reply `true` if successful.
     */
    suspend fun xgroupDestroy(key: K, group: K): Boolean?

    /**
     * Set the current `group` id.
     *
     * @param streamOffset name of the stream containing the offset to set.
     * @param group name of the consumer group.
     * @return simple-reply OK.
     */
    suspend fun xgroupSetid(streamOffset: StreamOffset<K>, group: K): String?

    /**
     * Set the current `group` id.
     *
     * @param streamOffset name of the stream containing the offset to set.
     * @param group name of the consumer group.
     * @param entriesRead number of read entries for lag tracking.
     * @return simple-reply OK.
     * @since 8.0
     */
    suspend fun xgroupSetid(streamOffset: StreamOffset<K>, group: K, entriesRead: Long): String?

    /**
     * Retrieve information about the stream at `key`.
     *
     * @param key the stream key.
     * @return List<Any> array-reply.
     * @since 5.2
     */
    suspend fun xinfoStream(key: K): List<Any>

    /**
     * Retrieve information about the stream consumer groups at `key`.
     *
     * @param key the stream key.
     * @return List<Any> array-reply.
     * @since 5.2
     */
    suspend fun xinfoGroups(key: K): List<Any>

    /**
     * Retrieve information about consumer groups of group `group` and stream at `key`.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @return List<Any> array-reply.
     * @since 5.2
     */
    suspend fun xinfoConsumers(key: K, group: K): List<Any>

    /**
     * Get the length of a steam.
     *
     * @param key the stream key.
     * @return simple-reply the length of the stream.
     */
    suspend fun xlen(key: K): Long?

    /**
     * Read pending messages from a stream for a `group`.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @return List<Any> array-reply list pending entries.
     */
    suspend fun xpending(key: K, group: K): PendingMessages?

    /**
     * Read pending messages from a stream within a specific [Range].
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param range must not be `null`.
     * @param limit must not be `null`.
     * @return List<Any> array-reply list with members of the resulting stream.
     */
    fun xpending(key: K, group: K, range: Range<String>, limit: Limit): Flow<PendingMessage>

    /**
     * Read pending messages from a stream within a specific [Range].
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @param range must not be `null`.
     * @param limit must not be `null`.
     * @return List<Any> array-reply list with members of the resulting stream.
     */
    fun xpending(key: K, consumer: Consumer<K>, range: Range<String>, limit: Limit): Flow<PendingMessage>

    /**
     * Read pending messages from a stream within a specific [XPendingArgs].
     *
     * @param key the stream key.
     * @param args
     * @return List<Any> array-reply list with members of the resulting stream.
     * @since 6.1
     */
    fun xpending(key: K, args: XPendingArgs<K>): Flow<PendingMessage>

    /**
     * Read messages from a stream within a specific [Range].
     *
     * @param key the stream key.
     * @param range must not be `null`.
     * @return List<StreamMessage> array-reply list with members of the resulting stream.
     */
    fun xrange(key: K, range: Range<String>): Flow<StreamMessage<K, V>>

    /**
     * Read messages from a stream within a specific [Range] applying a [Limit].
     *
     * @param key the stream key.
     * @param range must not be `null`.
     * @param limit must not be `null`.
     * @return List<StreamMessage> array-reply list with members of the resulting stream.
     */
    fun xrange(key: K, range: Range<String>, limit: Limit): Flow<StreamMessage<K, V>>

    /**
     * Read messages from one or more [StreamOffset]s.
     *
     * @param streams the streams to read from.
     * @return List<StreamMessage> array-reply list with members of the resulting stream.
     */
    fun xread(vararg streams: StreamOffset<K>): Flow<StreamMessage<K, V>>

    /**
     * Read messages from one or more [StreamOffset]s.
     *
     * @param args read arguments.
     * @param streams the streams to read from.
     * @return List<StreamMessage> array-reply list with members of the resulting stream.
     */
    fun xread(args: XReadArgs, vararg streams: StreamOffset<K>): Flow<StreamMessage<K, V>>

    /**
     * Read messages from one or more [StreamOffset]s using a consumer group.
     *
     * @param consumer consumer/group.
     * @param streams the streams to read from.
     * @return List<StreamMessage> array-reply list with members of the resulting stream.
     */
    fun xreadgroup(consumer: Consumer<K>, vararg streams: StreamOffset<K>): Flow<StreamMessage<K, V>>

    /**
     * Read messages from one or more [StreamOffset]s using a consumer group.
     *
     * @param consumer consumer/group.
     * @param args read arguments.
     * @param streams the streams to read from.
     * @return List<StreamMessage> array-reply list with members of the resulting stream.
     */
    fun xreadgroup(consumer: Consumer<K>, args: XReadArgs, vararg streams: StreamOffset<K>): Flow<StreamMessage<K, V>>

    /**
     * Read messages from a stream within a specific [Range] in reverse order.
     *
     * @param key the stream key.
     * @param range must not be `null`.
     * @return List<StreamMessage> array-reply list with members of the resulting stream.
     */
    fun xrevrange(key: K, range: Range<String>): Flow<StreamMessage<K, V>>

    /**
     * Read messages from a stream within a specific [Range] applying a [Limit] in reverse order.
     *
     * @param key the stream key.
     * @param range must not be `null`.
     * @param limit must not be `null`.
     * @return List<StreamMessage> array-reply list with members of the resulting stream.
     */
    fun xrevrange(key: K, range: Range<String>, limit: Limit): Flow<StreamMessage<K, V>>

    /**
     * Trims the stream to `count` elements.
     *
     * @param key the stream key.
     * @param count length of the stream.
     * @return simple-reply number of removed entries.
     */
    suspend fun xtrim(key: K, count: Long): Long?

    /**
     * Trims the stream to `count` elements.
     *
     * @param key the stream key.
     * @param approximateTrimming @code true} to trim approximately using the `~` flag.
     * @param count length of the stream.
     * @return simple-reply number of removed entries.
     */
    suspend fun xtrim(key: K, approximateTrimming: Boolean, count: Long): Long?

    /**
     * Trims the stream within a specific [XTrimArgs].
     *
     * @param key the stream key.
     * @param args
     * @return simple-reply number of removed entries.
     * @since 6.1
     */
    suspend fun xtrim(key: K, args: XTrimArgs): Long?

}

