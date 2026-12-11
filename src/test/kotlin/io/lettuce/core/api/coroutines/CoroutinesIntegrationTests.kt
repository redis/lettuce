package io.lettuce.core.api.coroutines

import io.lettuce.TestTags
import io.lettuce.core.BitFieldArgs
import io.lettuce.core.Consumer
import io.lettuce.core.GeoArgs
import io.lettuce.core.GeoSearch
import io.lettuce.core.KeyValue
import io.lettuce.core.RedisClient
import io.lettuce.core.StreamDeletionPolicy
import io.lettuce.core.TestSupport
import io.lettuce.core.XGroupCreateArgs
import io.lettuce.core.ZPopArgs
import io.lettuce.core.XReadArgs.StreamOffset
import io.lettuce.core.api.StatefulRedisConnection
import io.lettuce.core.api.coroutines
import io.lettuce.core.cluster.RedisClusterClient
import io.lettuce.core.cluster.api.coroutines
import io.lettuce.core.codec.ByteArrayCodec
import io.lettuce.core.codec.RedisCodec
import io.lettuce.core.codec.StringCodec
import io.lettuce.core.models.stream.StreamEntryDeletionResult
import io.lettuce.core.sentinel.SentinelTestSettings
import io.lettuce.core.sentinel.api.coroutines
import io.lettuce.test.LettuceExtension
import io.lettuce.test.condition.EnabledOnCommand
import io.lettuce.test.condition.RedisConditions
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import javax.inject.Inject

/**
 * Integration tests for Kotlin Coroutine extensions.
 *
 * @author Mark Paluch
 * @author Taewoong Kim
 */
@Tag(TestTags.INTEGRATION_TEST)
@ExtendWith(LettuceExtension::class)
class CoroutinesIntegrationTests : TestSupport() {

    @Test
    @Inject
    internal fun shouldInvokeCoroutineCorrectlyForStandalone(connection: StatefulRedisConnection<String, String>) {

        runBlocking {

            val api = connection.coroutines()
            api.set("key", "value")

            assertThat(api.get("key")).isEqualTo("value")
        }
    }

    @Test
    @EnabledOnCommand("GEOSEARCH")
    @Inject
    internal fun shouldGeosearchWithDifferentKeyAndValueTypes(client: RedisClient) {

        client.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE)).use { connection ->
            runBlocking {
                val api = connection.coroutines()
                val member = "Palermo".toByteArray(Charsets.UTF_8)
                api.del(key, "destination")
                api.geoadd(key, 13.361389, 38.115556, member)

                val reference = GeoSearch.fromMember(member)
                val predicate = GeoSearch.byRadius(1.0, GeoArgs.Unit.km)

                assertThat(api.geosearch(key, reference, predicate).toList().single()).isEqualTo(member)
                assertThat(api.geosearch(key, reference, predicate, GeoArgs().withDistance()).toList().single().member)
                    .isEqualTo(member)
                assertThat(api.geosearchstore("destination", key, reference, predicate, GeoArgs(), false)).isEqualTo(1L)
                assertThat(api.zrange("destination", 0, -1).toList().single()).isEqualTo(member)
            }
        }
    }

    @Test
    @Inject
    internal fun shouldInvokeCoroutineCorrectlyForCluster(client: RedisClusterClient) {

        val connection = client.connect();
        runBlocking {

            val api = connection.coroutines()
            api.set("key", "value")

            assertThat(api.get("key")).isEqualTo("value")
        }

        connection.close();
    }

    @Test
    @EnabledOnCommand("HGETEX")
    @Inject
    internal fun shouldInvokeHashFieldExpiryCoroutines(connection: StatefulRedisConnection<String, String>) {

        runBlocking {

            val api = connection.coroutines()
            api.del(key)

            assertThat(api.hsetex(key, mapOf("one" to "1", "two" to "2"))).isEqualTo(1L)
            assertThat(api.hgetex(key, "one", "two").toList()).containsExactly(
                KeyValue.just("one", "1"),
                KeyValue.just("two", "2")
            )
            assertThat(api.hgetdel(key, "one").toList()).containsExactly(KeyValue.just("one", "1"))
            assertThat(api.hget(key, "one")).isNull()

            api.del(key)
        }
    }

    @Test
    @Inject
    internal fun shouldInvokeBitopCoroutines(connection: StatefulRedisConnection<String, String>) {

        assumeTrue(RedisConditions.of(connection).hasVersionGreaterOrEqualsTo("8.1.240"))

        runBlocking {

            val api = connection.coroutines()
            api.del(key, "one", "two")

            // one has bits {0, 1}, two has bit {1}
            api.setbit("one", 0L, 1)
            api.setbit("one", 1L, 1)
            api.setbit("two", 1L, 1)

            assertThat(api.bitopDiff(key, "one", "two")).isEqualTo(1L) // {0}
            assertThat(api.bitcount(key)).isEqualTo(1L)

            assertThat(api.bitopDiff1(key, "one", "two")).isEqualTo(1L) // {}
            assertThat(api.bitcount(key)).isEqualTo(0L)

            assertThat(api.bitopAndor(key, "one", "two")).isEqualTo(1L) // {1}
            assertThat(api.bitcount(key)).isEqualTo(1L)

            assertThat(api.bitopOne(key, "one", "two")).isEqualTo(1L) // {0}
            assertThat(api.bitcount(key)).isEqualTo(1L)

            api.del(key, "one", "two")
        }
    }

    @Test
    @EnabledOnCommand("XACKDEL") // Redis 8.2
    @Inject
    internal fun shouldInvokeStreamDeletionCoroutines(connection: StatefulRedisConnection<String, String>) {

        runBlocking {

            val api = connection.coroutines()
            api.del(key)

            val id1 = api.xadd(key, mapOf("field1" to "value1"))!!
            val id2 = api.xadd(key, mapOf("field2" to "value2"))!!
            val id3 = api.xadd(key, mapOf("field3" to "value3"))!!

            api.xgroupCreate(StreamOffset.from(key, "0-0"), "group", XGroupCreateArgs.Builder.mkstream())
            assertThat(api.xreadgroup(Consumer.from("group", "consumer"), StreamOffset.lastConsumed(key)).toList())
                .hasSize(3)

            assertThat(api.xackdel(key, "group", id1).toList()).containsExactly(StreamEntryDeletionResult.DELETED)
            assertThat(api.xackdel(key, "group", StreamDeletionPolicy.DELETE_REFERENCES, id2).toList())
                .containsExactly(StreamEntryDeletionResult.DELETED)

            assertThat(api.xdelex(key, id3).toList()).containsExactly(StreamEntryDeletionResult.DELETED)
            assertThat(api.xdelex(key, StreamDeletionPolicy.KEEP_REFERENCES, "999999-0").toList())
                .containsExactly(StreamEntryDeletionResult.NOT_FOUND)

            api.del(key)
        }
    }

    @Test
    @EnabledOnCommand("EXPIRETIME") // Redis 7.0
    @Inject
    internal fun shouldInvokeCoroutineCorrectlyForSentinel(client: RedisClient) {

        val connection = client.connectSentinel(SentinelTestSettings.SENTINEL_URI)

        runBlocking {

            val api = connection.coroutines()

            assertThat(api.master(SentinelTestSettings.MASTER_ID)).isNotEmpty
            assertThat(api.replicas(SentinelTestSettings.MASTER_ID)).isNotEmpty
        }

        connection.close()
    }

    /**
     * The coroutines API returns the set bit offsets.
     */
    @Test
    @EnabledOnCommand("BITRANGEINTARRAY")
    @Inject
    internal fun shouldInvokeBitrangeintarrayCoroutines(connection: StatefulRedisConnection<String, String>) {

        runBlocking {

            val api = connection.coroutines()
            api.del("bitrangeintarray")
            api.bitfield("bitrangeintarray", BitFieldArgs.Builder.set(BitFieldArgs.unsigned(32), 0, 2172748161L))

            assertThat(api.bitrangeintarray("bitrangeintarray", 0, -1)).isEqualTo(listOf(0L, 7L, 8L, 15L, 16L, 23L, 24L, 31L))

            api.del("bitrangeintarray")
        }
    }

    /**
     * A member that does not exist yields a null element instead of throwing.
     */
    @Test
    @Inject
    internal fun shouldReturnNullElementsForGeopos(connection: StatefulRedisConnection<String, String>) {

        runBlocking {

            val api = connection.coroutines()
            api.del(key)
            api.geoadd(key, 13.361389, 38.115556, "Palermo")

            val result = api.geopos(key, "Palermo", "nosuchmember")

            assertThat(result).hasSize(2)
            assertThat(result[0]).isNotNull
            assertThat(result[1]).isNull()

            api.del(key)
        }
    }

    /**
     * A failed overflow operation yields a null element instead of throwing.
     */
    @Test
    @Inject
    internal fun shouldReturnNullElementsForBitfield(connection: StatefulRedisConnection<String, String>) {

        runBlocking {

            val api = connection.coroutines()
            api.del(key)

            val args = BitFieldArgs.Builder.overflow(BitFieldArgs.OverflowType.FAIL)
                .incrBy(BitFieldArgs.unsigned(2), 0, 5)
                .incrBy(BitFieldArgs.unsigned(2), 0, 1)

            assertThat(api.bitfield(key, args)).containsExactly(null, 1L)

            api.del(key)
        }
    }

    /**
     * Empty slots yield null elements.
     */
    @Test
    @EnabledOnCommand("ARMGET")
    @Inject
    internal fun shouldReturnNullElementsForArrayReads(connection: StatefulRedisConnection<String, String>) {

        runBlocking {

            val api = connection.coroutines()
            api.del(key)
            api.arset(key, 0, "a")
            api.arset(key, 2, "c")

            assertThat(api.armget(key, 0, 1, 2)).containsExactly("a", null, "c")
            assertThat(api.argetrange(key, 0, 2)).containsExactly("a", null, "c")

            api.del(key)
        }
    }

    /**
     * An unknown ACL user yields null instead of throwing.
     */
    @Test
    @Inject
    internal fun shouldReturnNullForUnknownAclUser(connection: StatefulRedisConnection<String, String>) {

        runBlocking {

            val api = connection.coroutines()

            assertThat(api.aclGetuser("nosuchuser")).isNull()
            assertThat(api.aclGetuser("default")).isNotEmpty
        }
    }

    /**
     * Popping from empty sorted sets yields an empty KeyValue, never null.
     */
    @Test
    @EnabledOnCommand("ZMPOP")
    @Inject
    internal fun shouldReturnEmptyKeyValueForZmpopOnEmptySets(connection: StatefulRedisConnection<String, String>) {

        runBlocking {

            val api = connection.coroutines()
            api.del(key)

            assertThat(api.zmpop(ZPopArgs.Builder.min(), key).hasValue()).isFalse()
            assertThat(api.zmpop(2, ZPopArgs.Builder.min(), key).hasValue()).isFalse()
            assertThat(api.bzmpop(0.05, ZPopArgs.Builder.min(), key).hasValue()).isFalse()
        }
    }

    /**
     * An unknown sentinel master yields null instead of throwing.
     */
    @Test
    @Inject
    internal fun shouldReturnNullForUnknownSentinelMaster(client: RedisClient) {

        client.connectSentinel(SentinelTestSettings.SENTINEL_URI).use { connection ->
            runBlocking {

                val api = connection.coroutines()

                assertThat(api.getMasterAddrByName("nosuchmaster")).isNull()
                assertThat(api.getMasterAddrByName(SentinelTestSettings.MASTER_ID)).isNotNull
            }
        }
    }
}