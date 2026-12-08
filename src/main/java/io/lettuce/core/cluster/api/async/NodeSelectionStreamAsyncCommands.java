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
package io.lettuce.core.cluster.api.async;

import java.util.List;
import java.util.Map;

import io.lettuce.core.*;
import io.lettuce.core.XReadArgs.StreamOffset;
import io.lettuce.core.models.stream.ClaimedMessages;
import io.lettuce.core.models.stream.PendingMessage;
import io.lettuce.core.models.stream.PendingMessages;
import io.lettuce.core.models.stream.StreamEntryDeletionResult;

/**
 * Asynchronous executed commands on a node selection for Streams.
 *
 * @param <K> Key type.
 * @param <V> Value type.
 * @author Mark Paluch
 * @since 5.1
 */
public interface NodeSelectionStreamAsyncCommands<K, V> {

    /**
     * Acknowledge one or more messages as processed.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param messageIds message Id's to acknowledge.
     * @return simple-reply the length of acknowledged messages.
     */
    AsyncExecutions<Long> xack(K key, K group, String... messageIds);

    /**
     * Acknowledge and delete one or more messages from the stream and consumer group. Returns detailed results for each message
     * ID indicating whether it was deleted, not found, or not deleted due to pending references.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param messageIds message Id's to acknowledge and delete.
     * @return List of {@link StreamEntryDeletionResult} indicating the result for each message ID.
     * @since 6.8
     */
    AsyncExecutions<List<StreamEntryDeletionResult>> xackdel(K key, K group, String... messageIds);

    /**
     * Acknowledge and delete one or more messages from the stream and consumer group with a specific deletion policy. Returns
     * detailed results for each message ID indicating whether it was deleted, not found, or not deleted due to pending
     * references.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param policy the deletion policy to apply.
     * @param messageIds message Id's to acknowledge and delete.
     * @return List of {@link StreamEntryDeletionResult} indicating the result for each message ID.
     * @since 6.8
     */
    AsyncExecutions<List<StreamEntryDeletionResult>> xackdel(K key, K group, StreamDeletionPolicy policy, String... messageIds);

    /**
     * Negatively acknowledge a single pending message in a consumer group, making it immediately available for reconsumption by
     * other consumers (using {@code XREADGROUP CLAIM}). Depending on the {@link XNackMode}, the delivery counter is adjusted to
     * reflect the reason for the NACK.
     * <p>
     * NACKing a single message is expected to be the dominant case; this overload avoids the array allocation incurred by the
     * varargs variant.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param mode the nacking mode.
     * @param messageId message Id to negatively acknowledge.
     * @return the number of messages successfully NACKed.
     * @since 7.6
     */
    AsyncExecutions<Long> xnack(K key, K group, XNackMode mode, String messageId);

    /**
     * Negatively acknowledge one or more pending messages in a consumer group, making them immediately available for
     * reconsumption by other consumers (using {@code XREADGROUP CLAIM}). Depending on the {@link XNackMode}, the delivery
     * counter is adjusted to reflect the reason for the NACK.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param mode the nacking mode.
     * @param messageIds message Id's to negatively acknowledge.
     * @return the number of messages successfully NACKed.
     * @since 7.6
     */
    AsyncExecutions<Long> xnack(K key, K group, XNackMode mode, String... messageIds);

    /**
     * Append a message to the stream {@code key}.
     *
     * @param key the stream key.
     * @param body message body.
     * @return simple-reply the message Id.
     */
    AsyncExecutions<String> xadd(K key, Map<K, V> body);

    /**
     * Append a message to the stream {@code key}.
     *
     * @param key the stream key.
     * @param args
     * @param body message body.
     * @return simple-reply the message Id.
     */
    AsyncExecutions<String> xadd(K key, XAddArgs args, Map<K, V> body);

    /**
     * Append a message to the stream {@code key}.
     *
     * @param key the stream key.
     * @param keysAndValues message body.
     * @return simple-reply the message Id.
     */
    AsyncExecutions<String> xadd(K key, Object... keysAndValues);

    /**
     * Append a message to the stream {@code key}.
     *
     * @param key the stream key.
     * @param args
     * @param keysAndValues message body.
     * @return simple-reply the message Id.
     */
    AsyncExecutions<String> xadd(K key, XAddArgs args, Object... keysAndValues);

    /**
     * Gets ownership of one or multiple messages in the Pending Entries List of a given stream consumer group.
     *
     * @param key the stream key.
     * @param args
     * @return simple-reply the claimed stream messages.
     * @since 6.1
     */
    AsyncExecutions<ClaimedMessages<K, V>> xautoclaim(K key, XAutoClaimArgs<K> args);

    /**
     * Configure idempotency parameters for a stream.
     *
     * @param key the stream key.
     * @param args configuration arguments.
     * @return simple-reply OK.
     * @since 7.3
     */
    AsyncExecutions<String> xcfgset(K key, XCfgSetArgs args);

    /**
     * Gets ownership of one or multiple messages in the Pending Entries List of a given stream consumer group.
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @param minIdleTime
     * @param messageIds message Id's to claim.
     * @return simple-reply the {@link StreamMessage}.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xclaim(K key, Consumer<K> consumer, long minIdleTime, String... messageIds);

    /**
     * Gets ownership of one or multiple messages in the Pending Entries List of a given stream consumer group.
     * <p>
     * Note that setting the {@code JUSTID} flag (calling this method with {@link XClaimArgs#justid()}) suppresses the message
     * bode and {@link StreamMessage#getBody()} is {@code null}.
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @param args
     * @param messageIds message Id's to claim.
     * @return simple-reply the {@link StreamMessage}.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xclaim(K key, Consumer<K> consumer, XClaimArgs args, String... messageIds);

    /**
     * Removes the specified entries from the stream. Returns the number of items deleted, that may be different from the number
     * of IDs passed in case certain IDs do not exist.
     *
     * @param key the stream key.
     * @param messageIds stream message Id's.
     * @return simple-reply number of removed entries.
     */
    AsyncExecutions<Long> xdel(K key, String... messageIds);

    /**
     * Extended delete operation that removes the specified entries from the stream and returns detailed results for each
     * message ID indicating whether it was deleted, not found, or not deleted due to acknowledgment status.
     *
     * @param key the stream key.
     * @param messageIds stream message Id's.
     * @return List of {@link StreamEntryDeletionResult} indicating the result for each message ID.
     * @since 6.8
     */
    AsyncExecutions<List<StreamEntryDeletionResult>> xdelex(K key, String... messageIds);

    /**
     * Extended delete operation that removes the specified entries from the stream with a specific deletion policy and returns
     * detailed results for each message ID indicating whether it was deleted, not found, or not deleted due to acknowledgment
     * status.
     *
     * @param key the stream key.
     * @param policy the deletion policy to apply.
     * @param messageIds stream message Id's.
     * @return List of {@link StreamEntryDeletionResult} indicating the result for each message ID.
     * @since 6.8
     */
    AsyncExecutions<List<StreamEntryDeletionResult>> xdelex(K key, StreamDeletionPolicy policy, String... messageIds);

    /**
     * Create a consumer group.
     *
     * @param streamOffset name of the stream containing the offset to set.
     * @param group name of the consumer group.
     * @return simple-reply {@code true} if successful.
     */
    AsyncExecutions<String> xgroupCreate(StreamOffset<K> streamOffset, K group);

    /**
     * Create a consumer group.
     *
     * @param streamOffset name of the stream containing the offset to set.
     * @param group name of the consumer group.
     * @param args
     * @return simple-reply {@code true} if successful.
     * @since 5.2
     */
    AsyncExecutions<String> xgroupCreate(StreamOffset<K> streamOffset, K group, XGroupCreateArgs args);

    /**
     * Create a consumer from a consumer group.
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @return simple-reply {@code true} if successful.
     * @since 6.1
     */
    AsyncExecutions<Boolean> xgroupCreateconsumer(K key, Consumer<K> consumer);

    /**
     * Delete a consumer from a consumer group.
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @return Long integer-reply number of pending messages.
     */
    AsyncExecutions<Long> xgroupDelconsumer(K key, Consumer<K> consumer);

    /**
     * Destroy a consumer group.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @return simple-reply {@code true} if successful.
     */
    AsyncExecutions<Boolean> xgroupDestroy(K key, K group);

    /**
     * Set the current {@code group} id.
     *
     * @param streamOffset name of the stream containing the offset to set.
     * @param group name of the consumer group.
     * @return simple-reply OK.
     */
    AsyncExecutions<String> xgroupSetid(StreamOffset<K> streamOffset, K group);

    /**
     * Set the current {@code group} id.
     *
     * @param streamOffset name of the stream containing the offset to set.
     * @param group name of the consumer group.
     * @param entriesRead number of read entries for lag tracking.
     * @return simple-reply OK.
     * @since 8.0
     */
    AsyncExecutions<String> xgroupSetid(StreamOffset<K> streamOffset, K group, long entriesRead);

    /**
     * Retrieve information about the stream at {@code key}.
     *
     * @param key the stream key.
     * @return List&lt;Object&gt; array-reply.
     * @since 5.2
     */
    AsyncExecutions<List<Object>> xinfoStream(K key);

    /**
     * Retrieve information about the stream consumer groups at {@code key}.
     *
     * @param key the stream key.
     * @return List&lt;Object&gt; array-reply.
     * @since 5.2
     */
    AsyncExecutions<List<Object>> xinfoGroups(K key);

    /**
     * Retrieve information about consumer groups of group {@code group} and stream at {@code key}.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @return List&lt;Object&gt; array-reply.
     * @since 5.2
     */
    AsyncExecutions<List<Object>> xinfoConsumers(K key, K group);

    /**
     * Get the length of a steam.
     *
     * @param key the stream key.
     * @return simple-reply the length of the stream.
     */
    AsyncExecutions<Long> xlen(K key);

    /**
     * Read pending messages from a stream for a {@code group}.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @return List&lt;Object&gt; array-reply list pending entries.
     */
    AsyncExecutions<PendingMessages> xpending(K key, K group);

    /**
     * Read pending messages from a stream within a specific {@link Range}.
     *
     * @param key the stream key.
     * @param group name of the consumer group.
     * @param range must not be {@code null}.
     * @param limit must not be {@code null}.
     * @return List&lt;Object&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<PendingMessage>> xpending(K key, K group, Range<String> range, Limit limit);

    /**
     * Read pending messages from a stream within a specific {@link Range}.
     *
     * @param key the stream key.
     * @param consumer consumer identified by group name and consumer key.
     * @param range must not be {@code null}.
     * @param limit must not be {@code null}.
     * @return List&lt;Object&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<PendingMessage>> xpending(K key, Consumer<K> consumer, Range<String> range, Limit limit);

    /**
     * Read pending messages from a stream within a specific {@link XPendingArgs}.
     *
     * @param key the stream key.
     * @param args
     * @return List&lt;Object&gt; array-reply list with members of the resulting stream.
     * @since 6.1
     */
    AsyncExecutions<List<PendingMessage>> xpending(K key, XPendingArgs<K> args);

    /**
     * Read messages from a stream within a specific {@link Range}.
     *
     * @param key the stream key.
     * @param range must not be {@code null}.
     * @return List&lt;StreamMessage&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xrange(K key, Range<String> range);

    /**
     * Read messages from a stream within a specific {@link Range} applying a {@link Limit}.
     *
     * @param key the stream key.
     * @param range must not be {@code null}.
     * @param limit must not be {@code null}.
     * @return List&lt;StreamMessage&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xrange(K key, Range<String> range, Limit limit);

    /**
     * Read messages from one or more {@link StreamOffset}s.
     *
     * @param streams the streams to read from.
     * @return List&lt;StreamMessage&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xread(StreamOffset<K>... streams);

    /**
     * Read messages from one or more {@link StreamOffset}s.
     *
     * @param args read arguments.
     * @param streams the streams to read from.
     * @return List&lt;StreamMessage&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xread(XReadArgs args, StreamOffset<K>... streams);

    /**
     * Read messages from one or more {@link StreamOffset}s using a consumer group.
     *
     * @param consumer consumer/group.
     * @param streams the streams to read from.
     * @return List&lt;StreamMessage&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xreadgroup(Consumer<K> consumer, StreamOffset<K>... streams);

    /**
     * Read messages from one or more {@link StreamOffset}s using a consumer group.
     *
     * @param consumer consumer/group.
     * @param args read arguments.
     * @param streams the streams to read from.
     * @return List&lt;StreamMessage&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xreadgroup(Consumer<K> consumer, XReadArgs args, StreamOffset<K>... streams);

    /**
     * Read messages from a stream within a specific {@link Range} in reverse order.
     *
     * @param key the stream key.
     * @param range must not be {@code null}.
     * @return List&lt;StreamMessage&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xrevrange(K key, Range<String> range);

    /**
     * Read messages from a stream within a specific {@link Range} applying a {@link Limit} in reverse order.
     *
     * @param key the stream key.
     * @param range must not be {@code null}.
     * @param limit must not be {@code null}.
     * @return List&lt;StreamMessage&gt; array-reply list with members of the resulting stream.
     */
    AsyncExecutions<List<StreamMessage<K, V>>> xrevrange(K key, Range<String> range, Limit limit);

    /**
     * Trims the stream to {@code count} elements.
     *
     * @param key the stream key.
     * @param count length of the stream.
     * @return simple-reply number of removed entries.
     */
    AsyncExecutions<Long> xtrim(K key, long count);

    /**
     * Trims the stream to {@code count} elements.
     *
     * @param key the stream key.
     * @param approximateTrimming {@code true} to trim approximately using the {@code ~} flag.
     * @param count length of the stream.
     * @return simple-reply number of removed entries.
     */
    AsyncExecutions<Long> xtrim(K key, boolean approximateTrimming, long count);

    /**
     * Trims the stream within a specific {@link XTrimArgs}.
     *
     * @param key the stream key.
     * @param args
     * @return simple-reply number of removed entries.
     * @since 6.1
     */
    AsyncExecutions<Long> xtrim(K key, XTrimArgs args);

}
