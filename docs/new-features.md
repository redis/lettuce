# New & Noteworthy


## What's new in Lettuce 8.0

- **Redis TimeSeries support.** All 21 `TS.*` commands are available through `RedisTimeSeriesCommands` and its asynchronous, reactive, Kotlin coroutine and node-selection flavors, on Redis 8.0 and later. This includes multiple aggregations per range query, `GROUPBY` with reducers, `TS.READ` with `BLOCK`, `TS.QUERYLABELS` and the multi-key `TS.NRANGE`/`TS.NREVRANGE`; several aggregations in one range query need Redis 8.8, and `TS.READ`, `TS.QUERYLABELS`, `TS.NRANGE` and `TS.NREVRANGE` need Redis 8.10. In Redis Cluster, `TS.MADD` is split by slot and the label-index commands run on one node. See [Redis TimeSeries](user-guide/timeseries.md).
- **Project Reactor is no longer needed for the synchronous and asynchronous APIs.** `reactor-core` is still a dependency of `lettuce-core`, but applications that use only `sync()`/`async()` can exclude it. The parts that still need Reactor are:
  - the reactive API (`reactive()`, `commands(...ReactiveCommands.factory())`);
  - the Kotlin coroutines API;
  - the deprecated `RedisCredentialsProvider`.

  Internally, connection setup, reconnection, Sentinel and Master/Replica topology discovery, the event bus and trace-context propagation no longer use Reactor.
  When compiling without Reactor on the classpath, pass a typed `CredentialsProvider` to `RedisURI.setCredentialsProvider(...)` and `RedisURI.Builder.withAuthentication(...)`, for example a variable, a cast, `CredentialsProvider.from(...)` or `StaticCredentialsProvider`. A bare lambda doesn't compile, because the compiler needs Reactor to choose between those methods' two overloads.
- `connectAsync(...)` failures now report the original cause and message, as `connect(...)` does. Previously the asynchronous path could surface a `RedisConnectionException` with a `null` message that wrapped a `CompletionException`.
- `RedisClient` and `RedisClusterClient` connections read `ClientOptions` once when they are created and use that instance throughout initialization, so a concurrent `setOptions(...)` no longer mixes settings within one connection. `DefaultEndpoint.getClientOptions()` returns the options an endpoint was created with. See [Client Options](advanced-usage/client-options.md).
- `MultiDbClient` connections now do the handshake with the `ClientOptions` of their `DatabaseConfig`. Before, the handshake ignored `DatabaseConfig.Builder.clientOptions(...)` and always used the default options, so the protocol version, `pingBeforeActivateConnection` and the maintenance notifications settings configured there had no effect on it.
- Deprecated `AbstractRedisClient.createHandshake(ConnectionState)` in favor of `createHandshake(ConnectionState, ClientOptions)`, and `RedisClient.newStatefulRedisConnection(RedisChannelWriter, PushHandler, RedisCodec, Duration)` in favor of the overload that takes the JSON parser. `RedisClient` and `RedisClusterClient` create the handshake through the new overload, so a subclass that overrides `createHandshake(ConnectionState)` needs to override `createHandshake(ConnectionState, ClientOptions)` instead.
- RESP3 replies are now decoded the same way inside transactions and on Pub/Sub connections as on regular connections. On a Pub/Sub connection, a command that returns a RESP3 boolean no longer fails with `UnsupportedOperationException`. Some RESP3 map and set replies whose first element is `message` or `pmessage` are no longer mistaken for Pub/Sub messages. Before, such a reply went to the Pub/Sub listeners and the command never completed.
- **Set member expiration (Redis 8.12).** Per-member time to live on sets through `RedisSetCommands` and its asynchronous, reactive, Kotlin coroutine and node-selection flavors: [`SEXPIRE`](https://redis.io/docs/latest/commands/sexpire/), [`SPEXPIRE`](https://redis.io/docs/latest/commands/spexpire/), [`SEXPIREAT`](https://redis.io/docs/latest/commands/sexpireat/) and [`SPEXPIREAT`](https://redis.io/docs/latest/commands/spexpireat/) with the `ExpireArgs` conditions (`NX`, `XX`, `GT`, `LT`), [`STTL`](https://redis.io/docs/latest/commands/sttl/), [`SPTTL`](https://redis.io/docs/latest/commands/spttl/), [`SEXPIRETIME`](https://redis.io/docs/latest/commands/sexpiretime/), [`SPEXPIRETIME`](https://redis.io/docs/latest/commands/spexpiretime/), [`SPERSIST`](https://redis.io/docs/latest/commands/spersist/) and [`SADDEX`](https://redis.io/docs/latest/commands/saddex/) with the new `SAddExArgs` (`EX`, `PX`, `EXAT`, `PXAT`, `KEEPTTL`, `MNX`, `MXX`). Each method takes several members, returning one code per member, or a single member, returning the code itself; the codes follow the hash field expiration commands. Set members travel through the value codec, as in `SADD`. Expired members are handled by the server: they are absent from `SISMEMBER`, `SMEMBERS` and set operations, `SCARD` may still count them until they are reclaimed, and sorted-set commands refuse a set with member expirations.
- Support for the `CELL_SIZE` option on [`CMS.INITBYDIM`](https://redis.io/docs/latest/commands/cms.initbydim/) and [`CMS.INITBYPROB`](https://redis.io/docs/latest/commands/cms.initbyprob/) via a `CmsCellSize` overload of `cmsInitByDim`/`cmsInitByProb`, the `cell_size` field of [`CMS.INFO`](https://redis.io/docs/latest/commands/cms.info/) through `CMSInfoValue.getCellSize()`, and negative increments on [`CMS.INCRBY`](https://redis.io/docs/latest/commands/cms.incrby/) (Redis 8.12) — see [Probabilistic data structures](user-guide/probabilistic.md#count-min-sketch)
- Support for the [`BLESS`](https://redis.io/docs/latest/commands/bless-set/) command family (Redis 8.12) that protects keys from `maxmemory` eviction, through `blessSet`, `blessClear`, `blessGet` and `blessScan` on the sync, async, reactive, cluster node-selection and Kotlin APIs. `BlessFlag` models the blessing flags as an open set (`BlessFlag.NO_EVICT`, plus `BlessFlag.of(...)` for flags added by newer servers), `BlessScanArgs` carries the `COUNT` hint, and `ScanIterator.blessScan`, `ScanStream.blessScan` and `ScanFlow.blessScan` iterate blessed keys with the same cursor handling as `SCAN`, including per-node iteration on Redis Cluster
- **`BITRANGEINTARRAY`.** `bitrangeintarray` returns the offsets of the set bits, or with `BitRangeIntArrayArgs.zeros()` the clear bits, in a range of a string or native bitmap, with `LIMIT` paging; Redis 8.12 and later.
- **Atomic sorted-set moves (Redis 8.12).** [`ZMOVE`](https://github.com/redis/redis/blob/5dd0f4e4727d0c4e1d6b3458fc35f134921fb039/src/commands/zmove.json), [`BZMOVE`](https://github.com/redis/redis/blob/5dd0f4e4727d0c4e1d6b3458fc35f134921fb039/src/commands/bzmove.json) and [`ZMOVEMEMBER`](https://github.com/redis/redis/blob/5dd0f4e4727d0c4e1d6b3458fc35f134921fb039/src/commands/zmovemember.json) through `zmove`, `bzmove` and `zmovemember` on `RedisSortedSetCommands` and its asynchronous, reactive, Kotlin coroutine and node-selection flavors, with `ZMoveArgs` (`MIN`, `MAX` or `BYSCORE` with a `Range`, and `COUNT`), `BZMoveArgs` (`MIN` or `MAX` with the required blocking timeout, for example `BZMoveArgs.Builder.min(0.5)`, and `COUNT`) and `ZMoveMemberArgs` (`NX` or `XX`). The moved members come back with their scores, or `null` when nothing moved (an empty `Flux` in the reactive API). The single-member `zmovemember` returns the moved pair itself as a `ScoredValue`, or `null` (an empty `Mono` in the reactive API). Both keys must hash to the same slot in Redis Cluster.
- **The Kotlin coroutines API is no longer experimental.** `coroutines()`, the coroutine command interfaces, `ScanFlow` and the `multi` transaction extensions no longer need an opt-in. The `ExperimentalLettuceCoroutinesApi` marker is removed; see the breaking changes below.

### Breaking changes

Lettuce 8.0 removes the Reactor-based APIs deprecated in 7.8 and 7.9, and changes the Reactor-typed extension points that subclasses and custom implementations use.

- **Event bus:**
  - `EventBus.get()`, which returned a `Flux<Event>`, is removed. Use `subscribe(Consumer)` or `subscribe(Class, Consumer)`, which return a `Subscription`; see [Events](advanced-usage/events.md) for bridging to a `Flux`.
  - `EventBus.subscribe(Consumer)` is now abstract, so custom `EventBus` implementations must implement it.
  - `DefaultEventBus(Scheduler)` is replaced by `DefaultEventBus(EventExecutorGroup)` and `DefaultEventBus(EventExecutorGroup, int)`.
- **Tracing:**
  - `TraceContextProvider.getTraceContextLater()` is removed. Implement `getTraceContextAsync(Map)` instead.
  - `Tracing.getContext()`, `Tracing.clearContext()` and `Tracing.withTraceContextProvider(TraceContextProvider)` are removed. Use the methods of the same names on `AbstractRedisReactiveCommands.ReactorTraceContext`.
- **Reactive accessors:**
  - `reactive()` remains available on all stateful connection interfaces as a deprecated default method that delegates to `commands(...)` with the matching `*ReactiveCommands.factory()`.
  - The connection implementations no longer hold a reactive API instance. Removed:
    - the protected `reactive` fields;
    - the `newRedisReactiveCommandsImpl()` factory methods on `StatefulRedisConnectionImpl`, `StatefulRedisPubSubConnectionImpl` and `StatefulRedisClusterPubSubConnectionImpl`;
    - `newRedisAdvancedClusterReactiveCommandsImpl()` on `StatefulRedisClusterConnectionImpl`.

    Subclasses that override these methods are no longer called; obtain a custom reactive API through `commands(CommandsFactory)` instead.
  - `commands(CommandsFactory)` is now abstract on `StatefulRedisConnection`, `StatefulRedisClusterConnection`, `StatefulRedisPubSubConnection`, `StatefulRedisClusterPubSubConnection` and `StatefulRedisSentinelConnection`, so custom implementations of these interfaces must implement it.
- **Credentials:**
  - `StaticCredentialsProvider` and `TokenBasedRedisCredentialsProvider` implement only `CredentialsProvider`. They no longer implement `RedisCredentialsProvider`, `resolveCredentials()` or `credentials()`. Use `resolveCredentialsAsync()` and `subscribeToCredentials(...)`, or wrap a provider with `RedisCredentialsProvider.adapt(...)` where a `RedisCredentialsProvider` is required.
  - The deprecated `RedisURI.getCredentialsProvider()` returns such providers wrapped in an adapter, so don't cast its result to a concrete provider type. The adapter of an immediate provider such as `StaticCredentialsProvider` is still a `RedisCredentialsProvider.ImmediateRedisCredentialsProvider`, so code that checks for that interface and calls `resolveCredentialsNow()` keeps working. Otherwise use `RedisURI.getCredentialsProviderAsync()`. See [Authentication](user-guide/connecting-redis.md#authentication).
  - `ConnectionState.getCredentialsProvider()` and `ConnectionState.setCredentialsProvider(RedisCredentialsProvider)` are removed in favor of `getCredentialsProviderAsync()` and `setCredentialsProvider(CredentialsProvider)`.
  - On `RedisAuthenticationHandler`, the constructor and `createHandler(...)` variants that take a `RedisCredentialsProvider` are removed, as are `complete()` and `onNext(RedisCredentials)`.
- **Connection extension points:** these now use `Supplier<CompletionStage<SocketAddress>>` instead of `Mono<SocketAddress>`:
  - `RedisClient.getSocketAddress(RedisURI)`;
  - `RedisClusterClient.getSocketAddressSupplier(...)`;
  - `AbstractRedisClient.connectionBuilder(...)`;
  - `ConnectionBuilder.socketAddressSupplier(...)` and `socketAddress()`;
  - the `ConnectionWatchdog` and `MaintenanceAwareConnectionWatchdog` constructors and their `wrapSocketAddressSupplier(...)`.

  The watchdog constructors also no longer take a `ConnectionFacade`.
- **RESP3 map replies in transactions:** inside `MULTI`/`EXEC` on a RESP3 connection, commands whose result is built from the RESP3 reply types now return a RESP3 map reply as a `Map`, the same as outside a transaction. Before, they returned a flat `List` of keys and values. This affects `EVAL`, `EVALSHA` and `FCALL` (and their read-only variants) with `ScriptOutputType.OBJECT`, `FUNCTION LIST`, `CLUSTER LINKS`, and `dispatch(...)` with an `ObjectOutput`. Code that casts these `TransactionResult` entries to `List` must handle a `Map` instead. RESP2 connections are not affected.
- **RedisJSON:**
  - JSON commands now always send the path, including `JsonPath.ROOT_PATH` (`$`). Before, the root path was left out, so the server used the legacy `.` path. This changes the reply of the root-path calls, including the overloads without a path argument:
    - `jsonArrlen`, `jsonStrlen`, `jsonObjkeys` and `jsonObjlen` on a key that does not exist now fail with a `RedisCommandExecutionException`. Before, they returned `[null]` (`jsonObjkeys`: an empty list).
    - `jsonArrlen`, `jsonStrlen`, `jsonObjkeys` and `jsonObjlen` on a root of the wrong type (for example `jsonArrlen` on an object) now return `[null]`. Before, they failed.
    - `jsonType` on a key that does not exist now returns `[null]`. Before, it failed with a `NullPointerException`.

    To keep the legacy behavior, pass the deprecated `JsonPath.ROOT_PATH_LEGACY`.
  - The JSON commands reject `null` arguments with an `IllegalArgumentException`. Before, some were skipped: a `null` `JsonRangeArgs` in `jsonArrindex`, `null` options in `jsonGet`, `jsonGetRaw` and `jsonSet`, a `null` path, and `null` paths in `jsonGet` and `jsonGetRaw`. Use `JsonRangeArgs.Builder.defaults()`, `JsonGetArgs.Builder.defaults()` or `JsonSetArgs.Builder.defaults()` instead.
  - `jsonArrtrim(key, path, JsonRangeArgs)` is deprecated in favor of `jsonArrtrim(key, path, start, stop)`. `JsonRangeArgs` leaves out an index of `0`, so it can't express ranges such as `0 0`, which the server requires both indexes for.
  - `JsonPath.equals` now compares two `JsonPath` instances. Before, it compared the path against the other object, so `JsonPath.of("$").equals("$")` was `true` and two equal paths were not equal.
  - `RedisJsonCommands` and its other flavors gain `jsonArrtrim(K, JsonPath, int, int)`, so custom implementations of these interfaces must implement it.
- **Native transport availability checks:** `io.lettuce.core.EpollProvider` and `io.lettuce.core.KqueueProvider`, deprecated since 6.0, are removed. Use `io.lettuce.core.resource.EpollProvider.isAvailable()` and `io.lettuce.core.resource.KqueueProvider.isAvailable()` instead; only the import changes.
- **Kotlin:** the Kotlin coroutines API now needs Kotlin 2.2 or later, both for the compiler and for `kotlin-stdlib` at runtime. Before, it worked with Kotlin 1.4 and later. Lettuce is now built with Kotlin 2.4 and tested with `kotlinx-coroutines` 1.11. Applications that use only the Java APIs are not affected.
- **Kotlin opt-in marker:** `ExperimentalLettuceCoroutinesApi` is removed. Code that references it, such as `@OptIn(ExperimentalLettuceCoroutinesApi::class)`, no longer compiles: remove the reference, and remove `-Xopt-in=io.lettuce.core.ExperimentalLettuceCoroutinesApi` from your compiler arguments.
- **Kotlin coroutine nullability:** result types that did not allow `null` although Redis can reply with nil are now nullable, so Kotlin code that uses the results may need a null check or `!!`. `List<T>` becomes `List<T?>` for `geopos`, `bitfield`, `armget` and `argetrange` (a nil element used to throw or, for the array commands, put a null into a non-null list). `aclGetuser` now returns `List<Any>?` and sentinel `getMasterAddrByName` returns `SocketAddress?` (null for an unknown user or master; both used to throw `NoSuchElementException`). Elements of the per-path JSON results are nullable too (`jsonArrlen`, `jsonArrpop`, `jsonArrpopRaw`, `jsonArrappend`, `jsonArrindex`, `jsonArrinsert`, `jsonArrtrim`, `jsonMGet`, `jsonMGetRaw`, `jsonNumincrby`, `jsonObjkeys`, `jsonObjlen`, `jsonStrappend`, `jsonStrlen`, `jsonToggle`), because Redis answers nil for a path that does not match.

## What's new in Lettuce 7.9

- Introduced a reactor-free credentials SPI: [`CredentialsProvider`](user-guide/connecting-redis.md#authentication) resolves credentials as a `CompletionStage` via `resolveCredentialsAsync()` and no longer requires Project Reactor. It adds a `from(Supplier)` factory and a nested `ImmediateCredentialsProvider` (`resolveCredentialsNow()`) for synchronous resolution, and supports streaming credentials through the callback-based `subscribeToCredentials(Consumer<RedisCredentials>, Consumer<Throwable>)` that returns an `io.lettuce.core.Subscription`. `RedisURI` now stores a `CredentialsProvider` and exposes `getCredentialsProviderAsync()`, `setCredentialsProvider(CredentialsProvider)` and `Builder.withAuthentication(CredentialsProvider)`. The reactive `RedisCredentialsProvider` (returning `Mono` through `resolveCredentials()`/`credentials()`) now extends `CredentialsProvider` and is deprecated; the reactive `RedisURI` accessors are retained as compatibility shims, so existing code keeps working. `RedisCredentialsProvider.adapt(CredentialsProvider)` wraps a `CredentialsProvider` for APIs that still require a `RedisCredentialsProvider`, such as a Spring Data Redis `RedisCredentialsProviderFactory`, and keeps streaming. An adapted `CredentialsProvider.ImmediateCredentialsProvider` stays a `RedisCredentialsProvider.ImmediateRedisCredentialsProvider`.
- Deprecated the Reactor-based `resolveCredentials()` of `StaticCredentialsProvider` and `resolveCredentials()`/`credentials()` of `TokenBasedRedisCredentialsProvider` in favor of `resolveCredentialsAsync()`, `resolveCredentialsNow()` and `subscribeToCredentials(...)`, which don't require Project Reactor.
- Deprecated the `Mono`-based connection extension points used by subclasses and custom connection plumbing: both `AbstractRedisClient.connectionBuilder(...)` overloads, `RedisClient.getSocketAddress(RedisURI)`, `RedisClusterClient.getSocketAddressSupplier(...)`, and the `ConnectionWatchdog` and `MaintenanceAwareConnectionWatchdog` constructors and their `wrapSocketAddressSupplier(...)`. Their signatures change in the next major release; there is no replacement yet.

## What's new in Lettuce 7.8

- Fixed [`LCS`](https://redis.io/docs/latest/commands/lcs/) for non-`String` key codecs and Redis Cluster through the new `lcs(key1, key2)` and `lcs(key1, key2, LcsArgs)` overloads on the sync, async, reactive, cluster node-selection and Kotlin APIs. The keys are now passed as regular key arguments, so they are encoded through the key codec and participate in cluster slot routing; `lcs(key1, key2)` returns the longest common substring as `V`. `LcsArgs.Builder` gained key-less entry points (`justLen()`, `withIdx()`, `minMatchLen(…)`, `withMatchLen()`). Deprecated `lcs(LcsArgs)`, `LcsArgs.Builder.keys(…)` and `LcsArgs.by(…)`, which encode the keys as plain strings and do not participate in slot routing
- Support for the unified [`ZRANGE`](https://redis.io/docs/latest/commands/zrange/) syntax introduced in Redis 6.2 through new `zrange` and `zrangeWithScores` overloads (list-returning, plus streaming-channel variants on the sync and async APIs) accepting a `ZRange` selector: `ZRange.byIndex(start, stop)`, `ZRange.byScore(range)` (`BYSCORE`) or `ZRange.byLex(range)` (`BYLEX`). Each selector exposes only the options the server accepts for its kind — `rev()` on all three, `limit(...)` on score and lexicographical ranges — and `zrangeWithScores` has no lexicographical overload because `BYLEX` cannot be combined with `WITHSCORES`, so illegal combinations do not compile. Available in the sync, async, reactive, cluster node-selection and Kotlin APIs — a single entry point covering the `ZREVRANGE`, `ZRANGEBYSCORE`, `ZREVRANGEBYSCORE`, `ZRANGEBYLEX` and `ZREVRANGEBYLEX` variants
- Deprecated the sorted-set range commands that Redis 6.2 superseded with the unified `ZRANGE` syntax: `zrangebylex`, `zrangebyscore`, `zrangebyscoreWithScores`, `zrevrange`, `zrevrangeWithScores`, `zrevrangebylex`, `zrevrangebyscore` and `zrevrangebyscoreWithScores` (all overloads, including the streaming-channel variants) on the sync, async, reactive and cluster node-selection APIs. Each `@deprecated` note names the `zrange`/`zrangeWithScores` overload and `ZRange` selector option (`rev()`, `limit(...)`) that replaces it. The Kotlin coroutine API no longer exposes these commands; use the `ZRange`-based `zrange`/`zrangeWithScores` functions instead
- Deprecated the server-assisted client-side caching support (`ClientSideCaching`, `CacheFrontend`, `CacheAccessor`, `RedisCache` in `io.lettuce.core.support.caching`). This implementation is legacy and incomplete and is scheduled for removal in a future major release. There is no replacement yet — a redesigned client-side caching API is planned.
- Fixed `ScriptOutputType.OBJECT` decoding so top-level scalar responses are returned directly instead of being treated as collections. Top-level integer responses now return `Long` instead of a one-element `List<Long>`; RESP arrays remain lists.
- Fixed `XAUTOCLAIM` reply decoding for pending entries that were deleted from the stream (the third reply element added in Redis 7.0). With `JUSTID`, those deleted IDs are no longer misreported as claimed messages through `ClaimedMessages.getMessages()`; they are now exposed through the new `ClaimedMessages.getDeletedIds()`, which returns an empty list on Redis before 7.0.
- Began making **Project Reactor an optional dependency** for the client's public API. Added `commands(CommandsFactory)` on the stateful connection interfaces (`StatefulRedisConnection` and the cluster, pub/sub and sentinel variants), which returns a command API bound to the connection and cached per factory. Command APIs now expose a static `factory()` — for example `RedisReactiveCommands.factory()` — so the reactive API can be obtained via `connection.commands(RedisReactiveCommands.factory())`. The `reactive()` accessor is deprecated in favor of this factory-based accessor.
- Deprecated the Reactor-based `EventBus.get()` (which returns a `Flux<Event>`) in favor of a callback-based subscription API: `EventBus.subscribe(Consumer<Event>)` and `EventBus.subscribe(Class<T>, Consumer<T>)`, each returning an `io.lettuce.core.Subscription` that is closed to stop delivery. This lets event consumers avoid a direct dependency on Project Reactor.
- Deprecated the Reactor (`Mono`) parts of the tracing SPI: `TraceContextProvider.getTraceContextLater()` (returning `Mono<TraceContext>`) is deprecated in favor of the callback-based `getTraceContextAsync(...)`, removing Project Reactor from the trace-context propagation path used by custom `TraceContextProvider` implementations.
## What's new in Lettuce 7.7

- [Probabilistic data structures (RedisBloom)](user-guide/probabilistic.md) support through `RedisBloomFilterCommands`, `RedisCuckooFilterCommands`, `RedisTopKCommands`, `RedisCMSCommands` and `RedisTDigestCommands`, with the respective async, reactive and Kotlin APIs — covering Bloom Filter (`BF.*`), Cuckoo Filter (`CF.*`), Top-K, Count-Min Sketch and T-Digest
- Support for the `HIMPORT` command family for bulk-loading hashes that share the same field names, declaring the field names once per connection and sending only values per hash — see [Hash Import](user-guide/hash-import.md)
- Support for the [`SUNIONCARD`](https://redis.io/docs/latest/commands/sunioncard/) and [`SDIFFCARD`](https://redis.io/docs/latest/commands/sdiffcard/) set cardinality commands
- Support for the [`LMOVEM`](https://redis.io/docs/latest/commands/lmovem/) and [`BLMOVEM`](https://redis.io/docs/latest/commands/blmovem/) multi-element list move commands
- Support for the `MAXCOUNT` and `MAXSIZE` options on [`XREAD`](https://redis.io/docs/latest/commands/xread/) and [`XREADGROUP`](https://redis.io/docs/latest/commands/xreadgroup/)
- Support for [`FT.ALIASLIST`](https://redis.io/docs/latest/commands/ft.aliaslist/) to list search index aliases
- Support for the `VISMEMBER` Vector Set command — see [Redis Vector Sets](user-guide/vector-sets.md)
- Support for [`CLIENT NO-TOUCH`](https://redis.io/docs/latest/commands/client-no-touch/) to control key access-time updates per connection

## What's new in Lettuce 7.2

- Support for [`FT.HYBRID`](https://redis.io/docs/latest/commands/ft.hybrid/) command enabling hybrid vector and full-text search queries
- Ability to expose upstream driver libraries in [`CLIENT SETINFO`](https://redis.io/docs/latest/commands/client-setinfo/) payload for better client identification

## What's new in Lettuce 7.1

- Support for [`XREADGROUP`](https://redis.io/docs/latest/commands/xreadgroup/) with `CLAIM` argument for atomic message claiming in Redis Streams consumer groups
- [Compare-and-Set (CAS) / Compare-and-Delete (CAD)](https://redis.io/docs/latest/commands/set/) commands through `DIGEST`, `DELEX` and `SET` extensions for optimistic locking patterns
- Support for [`MSETEX`](https://redis.io/docs/latest/commands/msetex/) command to atomically set multiple keys with expiration

## What's new in Lettuce 7.0

- [Maintenance events support](advanced-usage/events.md) for graceful handling of Redis maintenance operations enabling hitless upgrades
- Upgrade to [Netty 4.2](https://github.com/netty/netty/releases/tag/netty-4.2.0.Final) with adaptive memory allocator and improved threading model
- [RediSearch](user-guide/redis-search.md) cluster mode support with cursor sticking and read operation distribution across nodes
- String-based JSON API to avoid unnecessary byte-to-string conversions
- Removal of deprecated APIs as part of major version cleanup

## What’s new in Lettuce 6.8
- [RediSearch support](user-guide/redis-search.md) through `RediSearchCommands` and the respective reactive, async and Kotlin APIs

## What’s new in Lettuce 6.7
- [VectorSet support](user-guide/vector-sets.md) through `RedisVectorSetCommands` and the respective reactive, async and Kotlin APIs
- `ConnectionPoolSupport` also allows the user to provide custom connection validations

## What’s new in Lettuce 6.6
- Support `HGETDEL`, `HGETEX` and `HSETEX`
- Introduce command replay filter to avoid command replaying after reconnect
- Deprecate the STRALGO command and implement the LCS in its place
- Token based authentication integration with core extension

## What’s new in Lettuce 6.5

- [RedisJSON support](user-guide/redis-json.md) through `RedisJSONCommands` and the respective reactive, async and Kotlin APIs
- Complete support for all `CLUSTER` commands (added `CLUSTER MYSHARDID` and `CLUSTER LINKS`)
- Added support for the `CLIENT TRACKING` command
- Migrated the documentation to [MkDocs](https://www.mkdocs.org/)

## What’s new in Lettuce 6.4

- [Hash Field Expiration](https://redis.io/docs/latest/develop/data-types/hashes/#field-expiration) is now fully supported
- [Sharded Pub/Sub](https://redis.io/docs/latest/develop/interact/pubsub/#sharded-pubsub) is now fully supported
- Support `CLIENT KILL` with `[MAXAGE]` parameter and `HSCAN` with `NOVALUES` parameter

## What’s new in Lettuce 6.3

- [Redis Function support](user-guide/redis-functions.md) (`fcall` and `FUNCTION`
  commands).

- Support for Library Name and Version through `LettuceVersion`.
  Automated registration of the Lettuce library version upon connection
  handshake.

- Support for Micrometer Tracing to trace observations (distributed
  tracing and metrics).

## What’s new in Lettuce 6.2

- [`RedisCredentialsProvider`](user-guide/connecting-redis.md#authentication) abstraction to
  externalize credentials and credentials rotation.

- Retrieval of Redis Cluster node connections using `ConnectionIntent`
  to obtain read-only connections.

- Master/Replica now uses `SENTINEL REPLICAS` to discover replicas
  instead of `SENTINEL SLAVES`.

## What’s new in Lettuce 6.1

- Kotlin Coroutines support for `SCAN`/`HSCAN`/`SSCAN`/`ZSCAN` through
  `ScanFlow`.

- Command Listener API through
  `RedisClient.addListener(CommandListener)`.

- [Micrometer support](advanced-usage/observability.md#micrometer) through
  `MicrometerCommandLatencyRecorder`.

- [Experimental support for `io_uring`](advanced-usage/native-transports.md).

- Configuration of extended Keep-Alive options through
  `KeepAliveOptions` (only available for some transports/Java versions).

- Configuration of netty's `AddressResolverGroup` through
  `ClientResources`. Uses `DnsAddressResolverGroup` when
  `netty-resolver-dns` is on the classpath.

- Add support for Redis ACL commands.

- [Java Flight Recorder Events](advanced-usage/observability.md#java-flight-recorder-events-since-61)

## What’s new in Lettuce 6.0

- Support for RESP3 usage with Redis 6 along with RESP2/RESP3 handshake
  and protocol version discovery.

- ACL authentication using username and password or password-only
  authentication.

- Cluster topology refresh is now non-blocking.

- [Kotlin Coroutine Extensions](user-guide/kotlin-api.md).

- RxJava 3 support.

- Refined Scripting API accepting the Lua script either as `byte[]` or
  `String`.

- Connection and Queue failures now no longer throw an exception but
  properly associate the failure with the Future handle.

- Removal of deprecated API including timeout methods accepting
  `TimeUnit`. Use methods accepting `Duration` instead.

- Lots of internal refinements.

- `xpending` methods return now `List<PendingMessage>` and
  `PendingMessages`

- Spring support removed. Use Spring Data Redis for a seamless Spring
  integration with Lettuce.

- `AsyncConnectionPoolSupport.createBoundedObjectPool(…)` methods are
  now blocking to await pool initialization.

- `DecodeBufferPolicy` for fine-grained memory reclaim control.

- `RedisURI.toString()` renders masked password.

- `ClientResources.commandLatencyCollector(…)` refactored into
  `ClientResources.commandLatencyRecorder(…)` returning
  `CommandLatencyRecorder`.

## What’s new in Lettuce 5.3

- Improved SSL configuration supporting Cipher suite selection and
  PEM-encoded certificates.

- Fixed method signature for `randomkey()`.

- Un-deprecated `ClientOptions.pingBeforeActivateConnection` to allow
  connection verification during connection handshake.

## What’s new in Lettuce 5.2

- Allow randomization of read candidates using Redis Cluster.

- SSL support for Redis Sentinel.

## What’s new in Lettuce 5.1

- Add support for `ZPOPMIN`, `ZPOPMAX`, `BZPOPMIN`, `BZPOPMAX` commands.

- Add support for Redis Command Tracing through Brave, see [Configuring
  Client resources](advanced-usage/client-resources.md).

- Add support for [Redis
  Streams](https://redis.io/topics/streams-intro).

- Asynchronous `connect()` for Master/Replica connections.

- [Asynchronous Connection Pooling](advanced-usage/connection-pooling.md#asynchronous-connection-pooling)
  through `AsyncConnectionPoolSupport` and `AsyncPool`.

- Dedicated exceptions for Redis `LOADING`, `BUSY`, and `NOSCRIPT`
  responses.

- Commands in at-most-once mode (auto-reconnect disabled) are now
  canceled already on disconnect.

- Global command timeouts (also for reactive and asynchronous API usage)
  configurable through [Client Options](advanced-usage/client-options.md).

- Host and port mappers for Lettuce usage behind connection
  tunnels/proxies through `SocketAddressResolver`, see [Configuring
  Client resources](advanced-usage/client-resources.md).

- `SCRIPT LOAD` dispatch to all cluster nodes when issued through
  `RedisAdvancedClusterCommands`.

- Reactive `ScanStream` to iterate over the keyspace using `SCAN`
  commands.

- Transactions using Master/Replica connections are bound to the master
  node.

## What’s new in Lettuce 5.0

- New artifact coordinates: `io.lettuce:lettuce-core` and packages moved
  from `com.lambdaworks.redis` to `io.lettuce.core`.

- [Reactive API](user-guide/reactive-api.md) now Reactive Streams-based using
  [Project Reactor](https://projectreactor.io/).

- [Redis Command
  Interfaces](redis-command-interfaces.md) supporting
  dynamic command invocation and Redis Modules.

- Enhanced, immutable Key-Value objects.

- Asynchronous Cluster connect.

- Native transport support for Kqueue on macOS systems.

- Removal of support for Guava.

- Removal of deprecated `RedisConnection` and `RedisAsyncConnection`
  interfaces.

- Java 9 compatibility.

- HTML and PDF reference documentation along with a new project website:
  <https://redis.github.io/lettuce/>.

