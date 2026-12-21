/*
 * Copyright 2026, Redis Ltd. and Contributors
 * All rights reserved.
 *
 * Licensed under the MIT License.
 */
package io.lettuce.core.metadata;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import io.lettuce.core.protocol.ProtocolKeyword;

/**
 * The default {@link CommandMetadataSource}: the records of the commands of Redis 8.12.0, modules included. The table is the
 * {@code COMMAND} reply of that server, reduced to the command and subcommand names, the flags, the tips and whether the
 * command takes a key argument. A command takes a key argument if it has at least one key specification, or if its first key
 * position and its key step are both greater than zero. The source holds one record instance per command.
 */
enum BuiltinCommandMetadataSource implements CommandMetadataSource {

    INSTANCE;

    private final Map<CommandIdentity, CommandMetadata> commands = new HashMap<>();

    BuiltinCommandMetadataSource() {

        addCommands();

        // Corrections of the server metadata. Keep them narrow, and remove each one once the server reports it.

        // TOUCH is read-only and keyed, but it changes the last access time and must not be cached.
        add("TOUCH", true, set("readonly", "fast"), set("request_policy:multi_shard", "response_policy:agg_sum", "dont_cache"));
    }

    @Override
    public CommandMetadata resolve(ProtocolKeyword command, ProtocolKeyword subcommand) {

        if (command == null) {
            return null;
        }

        if (subcommand != null) {

            CommandMetadata metadata = commands.get(new CommandIdentity(command, subcommand));

            if (metadata != null) {
                return metadata;
            }
        }

        return commands.get(new CommandIdentity(command, null));
    }

    private void add(String command, boolean keyArguments, Set<String> flags, Set<String> tips) {
        add(command, null, keyArguments, flags, tips);
    }

    private void add(String command, String subcommand, boolean keyArguments, Set<String> flags, Set<String> tips) {
        commands.put(CommandIdentity.of(command, subcommand),
                new CommandMetadata(command, subcommand, flags, tips, keyArguments));
    }

    private static Set<String> set(String... values) {

        if (values.length == 0) {
            return Collections.emptySet();
        }

        return new LinkedHashSet<>(Arrays.asList(values));
    }

    /**
     * The table: command, subcommand if the record is of a subcommand, whether the command takes a key argument, flags, tips.
     */
    private void addCommands() {

        add("ACL", false, set(), set());
        add("ACL", "CAT", false, set("noscript", "loading", "stale"), set());
        add("ACL", "DELUSER", false, set("admin", "noscript", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("ACL", "DRYRUN", false, set("admin", "noscript", "loading", "stale"), set());
        add("ACL", "GENPASS", false, set("noscript", "loading", "stale"), set());
        add("ACL", "GETUSER", false, set("admin", "noscript", "loading", "stale"), set());
        add("ACL", "HELP", false, set("loading", "stale"), set());
        add("ACL", "LIST", false, set("admin", "noscript", "loading", "stale"), set());
        add("ACL", "LOAD", false, set("admin", "noscript", "loading", "stale"), set());
        add("ACL", "LOG", false, set("admin", "noscript", "loading", "stale"), set());
        add("ACL", "SAVE", false, set("admin", "noscript", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("ACL", "SETUSER", false, set("admin", "noscript", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("ACL", "USERS", false, set("admin", "noscript", "loading", "stale"), set());
        add("ACL", "WHOAMI", false, set("noscript", "loading", "stale"), set());
        add("APPEND", true, set("write", "denyoom", "fast"), set());
        add("ARCOUNT", true, set("readonly", "fast"), set());
        add("ARDEL", true, set("write", "fast"), set());
        add("ARDELRANGE", true, set("write"), set());
        add("ARGET", true, set("readonly", "fast"), set());
        add("ARGETRANGE", true, set("readonly"), set());
        add("ARGREP", true, set("readonly"), set());
        add("ARINFO", true, set("readonly"), set());
        add("ARINSERT", true, set("write", "denyoom", "fast"), set());
        add("ARLASTITEMS", true, set("readonly"), set());
        add("ARLEN", true, set("readonly", "fast"), set());
        add("ARMGET", true, set("readonly", "fast"), set());
        add("ARMSET", true, set("write", "denyoom", "fast"), set());
        add("ARNEXT", true, set("readonly", "fast"), set());
        add("AROP", true, set("readonly"), set());
        add("ARRING", true, set("write", "denyoom"), set());
        add("ARSCAN", true, set("readonly"), set());
        add("ARSEEK", true, set("write", "fast"), set());
        add("ARSET", true, set("write", "denyoom", "fast"), set());
        add("ASKING", false, set("fast"), set());
        add("AUTH", false, set("noscript", "loading", "stale", "fast", "no_auth", "allow_busy"), set());
        add("BACKUP", false, set(), set());
        add("BACKUP", "ABORT", false, set("admin", "noscript"), set());
        add("BACKUP", "CLEANUP", false, set("admin", "noscript"), set());
        add("BACKUP", "HELP", false, set("loading", "stale"), set());
        add("BACKUP", "LIST", false, set("admin", "stale"), set());
        add("BACKUP", "SEAL", false, set("admin", "noscript"), set());
        add("BACKUP", "START", false, set("admin", "noscript"), set());
        add("BACKUP", "STATUS", false, set("admin", "stale"), set());
        add("BF.ADD", true, set("write", "denyoom", "module"), set());
        add("BF.CARD", true, set("readonly", "module", "fast"), set());
        add("BF.DEBUG", true, set("readonly", "module", "fast"), set("dont_cache"));
        add("BF.EXISTS", true, set("readonly", "module", "fast"), set());
        add("BF.INFO", true, set("readonly", "module", "fast"), set("dont_cache"));
        add("BF.INSERT", true, set("write", "denyoom", "module"), set());
        add("BF.LOADCHUNK", true, set("write", "denyoom", "module"), set());
        add("BF.MADD", true, set("write", "denyoom", "module"), set());
        add("BF.MEXISTS", true, set("readonly", "module", "fast"), set());
        add("BF.RESERVE", true, set("write", "denyoom", "module"), set());
        add("BF.SCANDUMP", true, set("readonly", "module", "fast"), set("dont_cache"));
        add("BGREWRITEAOF", false, set("admin", "noscript", "no_async_loading"), set());
        add("BGSAVE", false, set("admin", "noscript", "no_async_loading"), set());
        add("BITCOUNT", true, set("readonly"), set());
        add("BITFIELD", true, set("write", "denyoom"), set());
        add("BITFIELD_RO", true, set("readonly", "fast"), set());
        add("BITOP", true, set("write", "denyoom"), set());
        add("BITPOS", true, set("readonly"), set());
        add("BITRANGEINTARRAY", true, set("readonly"), set());
        add("BLESS", false, set(), set());
        add("BLESS", "CLEAR", true, set("write", "fast"), set());
        add("BLESS", "GET", true, set("fast"), set());
        add("BLESS", "SCAN", false, set(), set("nondeterministic_output", "request_policy:special", "response_policy:special"));
        add("BLESS", "SET", true, set("write", "denyoom", "fast"), set());
        add("BLMOVE", true, set("write", "denyoom", "blocking"), set());
        add("BLMOVEM", true, set("write", "denyoom", "blocking"), set());
        add("BLMPOP", true, set("write", "blocking", "movablekeys"), set());
        add("BLPOP", true, set("write", "blocking"), set());
        add("BRPOP", true, set("write", "blocking"), set());
        add("BRPOPLPUSH", true, set("write", "denyoom", "blocking"), set());
        add("BZMOVE", true, set("write", "denyoom", "blocking"), set());
        add("BZMPOP", true, set("write", "blocking", "movablekeys"), set());
        add("BZPOPMAX", true, set("write", "blocking", "fast"), set());
        add("BZPOPMIN", true, set("write", "blocking", "fast"), set());
        add("CF.ADD", true, set("write", "denyoom", "module"), set());
        add("CF.ADDNX", true, set("write", "denyoom", "module"), set());
        add("CF.COMPACT", true, set("readonly", "module", "fast"), set());
        add("CF.COUNT", true, set("readonly", "module", "fast"), set());
        add("CF.DEBUG", true, set("readonly", "module", "fast"), set("dont_cache"));
        add("CF.DEL", true, set("write", "module", "fast"), set());
        add("CF.EXISTS", true, set("readonly", "module", "fast"), set());
        add("CF.INFO", true, set("readonly", "module", "fast"), set("dont_cache"));
        add("CF.INSERT", true, set("write", "denyoom", "module"), set());
        add("CF.INSERTNX", true, set("write", "denyoom", "module"), set());
        add("CF.LOADCHUNK", true, set("write", "denyoom", "module"), set());
        add("CF.MEXISTS", true, set("readonly", "module", "fast"), set());
        add("CF.RESERVE", true, set("write", "denyoom", "module"), set());
        add("CF.SCANDUMP", true, set("readonly", "module", "fast"), set("dont_cache"));
        add("CLIENT", false, set(), set());
        add("CLIENT", "CACHING", false, set("noscript", "loading", "stale"), set());
        add("CLIENT", "GETNAME", false, set("noscript", "loading", "stale"), set());
        add("CLIENT", "GETREDIR", false, set("noscript", "loading", "stale"), set());
        add("CLIENT", "HELP", false, set("loading", "stale"), set());
        add("CLIENT", "ID", false, set("noscript", "loading", "stale"), set());
        add("CLIENT", "INFO", false, set("noscript", "loading", "stale"), set("nondeterministic_output"));
        add("CLIENT", "KILL", false, set("admin", "noscript", "loading", "stale"), set());
        add("CLIENT", "LIST", false, set("admin", "noscript", "loading", "stale"), set("nondeterministic_output"));
        add("CLIENT", "NO-EVICT", false, set("admin", "noscript", "loading", "stale"), set());
        add("CLIENT", "NO-TOUCH", false, set("noscript", "loading", "stale"), set());
        add("CLIENT", "PAUSE", false, set("admin", "noscript", "loading", "stale"), set());
        add("CLIENT", "REPLY", false, set("noscript", "loading", "stale"), set());
        add("CLIENT", "SETINFO", false, set("noscript", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("CLIENT", "SETNAME", false, set("noscript", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("CLIENT", "TRACKING", false, set("noscript", "loading", "stale"), set());
        add("CLIENT", "TRACKINGINFO", false, set("noscript", "loading", "stale"), set());
        add("CLIENT", "UNBLOCK", false, set("admin", "noscript", "loading", "stale"), set());
        add("CLIENT", "UNPAUSE", false, set("admin", "noscript", "loading", "stale"), set());
        add("CLUSTER", false, set(), set());
        add("CLUSTER", "ADDSLOTS", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "ADDSLOTSRANGE", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "BUMPEPOCH", false, set("admin", "stale", "no_async_loading"), set("nondeterministic_output"));
        add("CLUSTER", "COUNT-FAILURE-REPORTS", false, set("admin", "loading", "stale"), set("nondeterministic_output"));
        add("CLUSTER", "COUNTKEYSINSLOT", false, set("stale"), set());
        add("CLUSTER", "DELSLOTS", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "DELSLOTSRANGE", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "FAILOVER", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "FLUSHSLOTS", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "FORGET", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "GETKEYSINSLOT", false, set("stale"), set("nondeterministic_output"));
        add("CLUSTER", "HELP", false, set("loading", "stale"), set());
        add("CLUSTER", "INFO", false, set("loading", "stale"), set("nondeterministic_output"));
        add("CLUSTER", "KEYSLOT", false, set("loading", "stale"), set());
        add("CLUSTER", "LINKS", false, set("loading", "stale"), set("nondeterministic_output"));
        add("CLUSTER", "MEET", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "MIGRATION", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "MYID", false, set("loading", "stale"), set());
        add("CLUSTER", "MYSHARDID", false, set("loading", "stale"), set("nondeterministic_output"));
        add("CLUSTER", "NODES", false, set("loading", "stale"), set("nondeterministic_output"));
        add("CLUSTER", "REPLICAS", false, set("admin", "loading", "stale"), set("nondeterministic_output"));
        add("CLUSTER", "REPLICATE", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "RESET", false, set("admin", "noscript", "stale"), set());
        add("CLUSTER", "SAVECONFIG", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "SET-CONFIG-EPOCH", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "SETSLOT", false, set("admin", "stale", "no_async_loading"), set());
        add("CLUSTER", "SHARDS", false, set("loading", "stale"), set("nondeterministic_output"));
        add("CLUSTER", "SLAVES", false, set("admin", "loading", "stale"), set("nondeterministic_output"));
        add("CLUSTER", "SLOT-STATS", false, set("loading", "stale"),
                set("nondeterministic_output", "request_policy:all_shards"));
        add("CLUSTER", "SLOTS", false, set("loading", "stale"), set("nondeterministic_output"));
        add("CLUSTER", "SYNCSLOTS", false, set("admin", "stale", "no_async_loading"), set("nondeterministic_output"));
        add("CMS.INCRBY", true, set("write", "denyoom", "module"), set());
        add("CMS.INFO", true, set("readonly", "module"), set("dont_cache"));
        add("CMS.INITBYDIM", true, set("write", "denyoom", "module"), set());
        add("CMS.INITBYPROB", true, set("write", "denyoom", "module"), set());
        add("CMS.MERGE", true, set("write", "denyoom", "module", "movablekeys"), set());
        add("CMS.QUERY", true, set("readonly", "module"), set());
        add("COMMAND", false, set("loading", "stale"), set("nondeterministic_output_order"));
        add("COMMAND", "COUNT", false, set("loading", "stale"), set());
        add("COMMAND", "DOCS", false, set("loading", "stale"), set("nondeterministic_output_order"));
        add("COMMAND", "GETKEYS", false, set("loading", "stale"), set());
        add("COMMAND", "GETKEYSANDFLAGS", false, set("loading", "stale"), set());
        add("COMMAND", "HELP", false, set("loading", "stale"), set());
        add("COMMAND", "INFO", false, set("loading", "stale"), set("nondeterministic_output_order"));
        add("COMMAND", "LIST", false, set("loading", "stale"), set("nondeterministic_output_order"));
        add("CONFIG", false, set(), set());
        add("CONFIG", "GET", false, set("admin", "noscript", "loading", "stale"), set());
        add("CONFIG", "HELP", false, set("loading", "stale"), set());
        add("CONFIG", "RESETSTAT", false, set("admin", "noscript", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("CONFIG", "REWRITE", false, set("admin", "noscript", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("CONFIG", "SET", false, set("admin", "noscript", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("COPY", true, set("write", "denyoom"), set());
        add("DBSIZE", false, set("readonly", "fast"), set("request_policy:all_shards", "response_policy:agg_sum"));
        add("DEBUG", false, set("admin", "noscript", "loading", "stale"), set());
        add("DECR", true, set("write", "denyoom", "fast"), set());
        add("DECRBY", true, set("write", "denyoom", "fast"), set());
        add("DEL", true, set("write"), set("request_policy:multi_shard", "response_policy:agg_sum"));
        add("DELEX", true, set("write", "fast"), set());
        add("DIGEST", true, set("readonly", "fast"), set());
        add("DISCARD", false, set("noscript", "loading", "stale", "fast", "allow_busy"), set());
        add("DUMP", true, set("readonly"), set("nondeterministic_output"));
        add("ECHO", false, set("loading", "stale", "fast"), set());
        add("EVAL", true, set("noscript", "stale", "skip_monitor", "no_mandatory_keys", "movablekeys", "script_runner"), set());
        add("EVALSHA", true, set("noscript", "stale", "skip_monitor", "no_mandatory_keys", "movablekeys", "script_runner"),
                set());
        add("EVALSHA_RO", true,
                set("readonly", "noscript", "stale", "skip_monitor", "no_mandatory_keys", "movablekeys", "script_runner"),
                set());
        add("EVAL_RO", true,
                set("readonly", "noscript", "stale", "skip_monitor", "no_mandatory_keys", "movablekeys", "script_runner"),
                set());
        add("EXEC", false, set("noscript", "loading", "stale", "skip_slowlog"), set());
        add("EXISTS", true, set("readonly", "fast"), set("request_policy:multi_shard", "response_policy:agg_sum"));
        add("EXPIRE", true, set("write", "fast"), set());
        add("EXPIREAT", true, set("write", "fast"), set());
        add("EXPIRETIME", true, set("readonly", "fast"), set());
        add("FAILOVER", false, set("admin", "noscript", "stale"), set());
        add("FCALL", true, set("noscript", "stale", "skip_monitor", "no_mandatory_keys", "movablekeys", "script_runner"),
                set());
        add("FCALL_RO", true,
                set("readonly", "noscript", "stale", "skip_monitor", "no_mandatory_keys", "movablekeys", "script_runner"),
                set());
        add("FLUSHALL", false, set("write"), set("request_policy:all_shards", "response_policy:all_succeeded"));
        add("FLUSHDB", false, set("write"), set("request_policy:all_shards", "response_policy:all_succeeded"));
        add("FT.ADD", true, set("write", "denyoom", "module"), set());
        add("FT.AGGREGATE", false, set("readonly", "module"), set("dont_cache"));
        add("FT.ALIASADD", false, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT.ALIASDEL", false, set("write", "module"), set("dont_cache"));
        add("FT.ALIASLIST", false, set("readonly", "module"), set("dont_cache"));
        add("FT.ALIASUPDATE", false, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT.ALTER", false, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT.CONFIG", false, set("readonly", "module"), set());
        add("FT.CONFIG", "GET", false, set("readonly", "module"), set("dont_cache"));
        add("FT.CONFIG", "HELP", false, set("readonly", "module"), set("dont_cache"));
        add("FT.CONFIG", "SET", false, set("write", "module"), set("dont_cache"));
        add("FT.CREATE", false, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT.CURSOR", false, set("readonly", "module"), set());
        add("FT.CURSOR", "DEL", false, set("readonly", "module"), set("request_policy:special", "dont_cache"));
        add("FT.CURSOR", "GC", false, set("readonly", "module"), set("dont_cache"));
        add("FT.CURSOR", "READ", false, set("readonly", "module"), set("request_policy:special", "dont_cache"));
        add("FT.DEL", true, set("write", "module"), set());
        add("FT.DICTADD", false, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT.DICTDEL", false, set("write", "module"), set("dont_cache"));
        add("FT.DICTDUMP", false, set("readonly", "module"), set("dont_cache"));
        add("FT.DROP", false, set("write", "module"), set());
        add("FT.DROPINDEX", false, set("write", "module"), set("dont_cache"));
        add("FT.EXPLAIN", false, set("readonly", "module"), set("dont_cache"));
        add("FT.EXPLAINCLI", false, set("readonly", "module"), set("dont_cache"));
        add("FT.GET", true, set("readonly", "module"), set("dont_cache"));
        add("FT.HYBRID", false, set("readonly", "module"), set("dont_cache"));
        add("FT.INFO", false, set("readonly", "module"), set("dont_cache"));
        add("FT.MGET", false, set("readonly", "module"), set("dont_cache"));
        add("FT.PROFILE", false, set("readonly", "module"), set("dont_cache"));
        add("FT.SAFEADD", true, set("write", "denyoom", "module"), set());
        add("FT.SEARCH", false, set("readonly", "module"), set("dont_cache"));
        add("FT.SPELLCHECK", false, set("readonly", "module"), set("dont_cache"));
        add("FT.SUGADD", true, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT.SUGDEL", true, set("write", "module"), set("dont_cache"));
        add("FT.SUGGET", true, set("readonly", "module"), set());
        add("FT.SUGLEN", true, set("readonly", "module"), set());
        add("FT.SYNADD", false, set("write", "denyoom", "module"), set());
        add("FT.SYNDUMP", false, set("readonly", "module"), set("dont_cache"));
        add("FT.SYNUPDATE", false, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT.TAGVALS", false, set("readonly", "module"), set("dont_cache"));
        add("FT._ALIASADDIFNX", false, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT._ALIASDELIFX", false, set("write", "module"), set("dont_cache"));
        add("FT._ALTERIFNX", false, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT._CREATEIFNX", false, set("write", "denyoom", "module"), set("dont_cache"));
        add("FT._DROPIFX", false, set("write", "module"), set());
        add("FT._DROPINDEXIFX", false, set("write", "module"), set("dont_cache"));
        add("FT._LIST", false, set("readonly", "module"), set("dont_cache"));
        add("FUNCTION", false, set(), set());
        add("FUNCTION", "DELETE", false, set("write", "noscript"),
                set("request_policy:all_shards", "response_policy:all_succeeded"));
        add("FUNCTION", "DUMP", false, set("noscript"), set());
        add("FUNCTION", "FLUSH", false, set("write", "noscript"),
                set("request_policy:all_shards", "response_policy:all_succeeded"));
        add("FUNCTION", "HELP", false, set("loading", "stale"), set());
        add("FUNCTION", "KILL", false, set("noscript", "allow_busy"),
                set("request_policy:all_shards", "response_policy:one_succeeded"));
        add("FUNCTION", "LIST", false, set("noscript"), set("nondeterministic_output_order"));
        add("FUNCTION", "LOAD", false, set("write", "denyoom", "noscript"),
                set("request_policy:all_shards", "response_policy:all_succeeded"));
        add("FUNCTION", "RESTORE", false, set("write", "denyoom", "noscript"),
                set("request_policy:all_shards", "response_policy:all_succeeded"));
        add("FUNCTION", "STATS", false, set("noscript", "allow_busy"),
                set("nondeterministic_output", "request_policy:all_shards", "response_policy:special"));
        add("GEOADD", true, set("write", "denyoom"), set());
        add("GEODIST", true, set("readonly"), set());
        add("GEOHASH", true, set("readonly"), set());
        add("GEOPOS", true, set("readonly"), set());
        add("GEORADIUS", true, set("write", "denyoom", "movablekeys"), set());
        add("GEORADIUSBYMEMBER", true, set("write", "denyoom", "movablekeys"), set());
        add("GEORADIUSBYMEMBER_RO", true, set("readonly"), set());
        add("GEORADIUS_RO", true, set("readonly"), set());
        add("GEOSEARCH", true, set("readonly"), set());
        add("GEOSEARCHSTORE", true, set("write", "denyoom"), set());
        add("GET", true, set("readonly", "fast"), set());
        add("GETBIT", true, set("readonly", "fast"), set());
        add("GETDEL", true, set("write", "fast"), set());
        add("GETEX", true, set("write", "fast"), set());
        add("GETRANGE", true, set("readonly"), set());
        add("GETSET", true, set("write", "denyoom", "fast"), set());
        add("HDEL", true, set("write", "fast"), set());
        add("HELLO", false, set("noscript", "loading", "stale", "fast", "no_auth", "allow_busy"), set());
        add("HEXISTS", true, set("readonly", "fast"), set());
        add("HEXPIRE", true, set("write", "fast"), set());
        add("HEXPIREAT", true, set("write", "fast"), set());
        add("HEXPIRETIME", true, set("readonly", "fast"), set());
        add("HGET", true, set("readonly", "fast"), set());
        add("HGETALL", true, set("readonly"), set("nondeterministic_output_order"));
        add("HGETDEL", true, set("write", "fast"), set());
        add("HGETEX", true, set("write", "fast"), set());
        add("HIMPORT", false, set(), set());
        add("HIMPORT", "DISCARD", false, set(), set("request_policy:all_shards"));
        add("HIMPORT", "DISCARDALL", false, set(), set("request_policy:all_shards"));
        add("HIMPORT", "PREPARE", false, set("denyoom"), set("request_policy:all_shards"));
        add("HIMPORT", "SET", true, set("write", "denyoom"), set());
        add("HINCRBY", true, set("write", "denyoom", "fast"), set());
        add("HINCRBYFLOAT", true, set("write", "denyoom", "fast"), set());
        add("HKEYS", true, set("readonly"), set("nondeterministic_output_order"));
        add("HLEN", true, set("readonly", "fast"), set());
        add("HMGET", true, set("readonly", "fast"), set());
        add("HMSET", true, set("write", "denyoom", "fast"), set());
        add("HOTKEYS", false, set(), set());
        add("HOTKEYS", "GET", false, set("admin", "noscript"),
                set("nondeterministic_output", "request_policy:special", "response_policy:special"));
        add("HOTKEYS", "HELP", false, set("loading", "stale"), set());
        add("HOTKEYS", "RESET", false, set("admin", "noscript"), set("request_policy:special"));
        add("HOTKEYS", "START", false, set("admin", "noscript"), set("request_policy:special"));
        add("HOTKEYS", "STOP", false, set("admin", "noscript"), set("request_policy:special"));
        add("HPERSIST", true, set("write", "fast"), set());
        add("HPEXPIRE", true, set("write", "fast"), set());
        add("HPEXPIREAT", true, set("write", "fast"), set());
        add("HPEXPIRETIME", true, set("readonly", "fast"), set());
        add("HPTTL", true, set("readonly", "fast"), set("nondeterministic_output"));
        add("HRANDFIELD", true, set("readonly"), set("nondeterministic_output"));
        add("HSCAN", true, set("readonly"), set("nondeterministic_output"));
        add("HSET", true, set("write", "denyoom", "fast"), set());
        add("HSETEX", true, set("write", "denyoom", "fast"), set());
        add("HSETNX", true, set("write", "denyoom", "fast"), set());
        add("HSTRLEN", true, set("readonly", "fast"), set());
        add("HTTL", true, set("readonly", "fast"), set("nondeterministic_output"));
        add("HVALS", true, set("readonly"), set("nondeterministic_output_order"));
        add("INCR", true, set("write", "denyoom", "fast"), set());
        add("INCRBY", true, set("write", "denyoom", "fast"), set());
        add("INCRBYFLOAT", true, set("write", "denyoom", "fast"), set());
        add("INCREX", true, set("write", "denyoom", "fast"), set());
        add("INFO", false, set("loading", "stale"),
                set("nondeterministic_output", "request_policy:all_shards", "response_policy:special"));
        add("JSON.ARRAPPEND", true, set("write", "denyoom", "module"), set());
        add("JSON.ARRINDEX", true, set("readonly", "module"), set());
        add("JSON.ARRINSERT", true, set("write", "denyoom", "module"), set());
        add("JSON.ARRLEN", true, set("readonly", "module"), set());
        add("JSON.ARRPOP", true, set("write", "module"), set());
        add("JSON.ARRTRIM", true, set("write", "module"), set());
        add("JSON.CLEAR", true, set("write", "module"), set());
        add("JSON.DEBUG", true, set("readonly", "module", "movablekeys"), set("dont_cache"));
        add("JSON.DEL", true, set("write", "module"), set());
        add("JSON.FORGET", true, set("write", "module"), set());
        add("JSON.GET", true, set("readonly", "module"), set());
        add("JSON.MERGE", true, set("write", "denyoom", "module"), set());
        add("JSON.MGET", true, set("readonly", "module"), set());
        add("JSON.MSET", true, set("write", "denyoom", "module"), set());
        add("JSON.NUMINCRBY", true, set("write", "module"), set());
        add("JSON.NUMMULTBY", true, set("write", "module"), set());
        add("JSON.NUMPOWBY", true, set("write", "module"), set());
        add("JSON.OBJKEYS", true, set("readonly", "module"), set());
        add("JSON.OBJLEN", true, set("readonly", "module"), set());
        add("JSON.RESP", true, set("readonly", "module"), set());
        add("JSON.SET", true, set("write", "denyoom", "module"), set());
        add("JSON.STRAPPEND", true, set("write", "denyoom", "module"), set());
        add("JSON.STRLEN", true, set("readonly", "module"), set());
        add("JSON.TOGGLE", true, set("write", "module"), set());
        add("JSON.TYPE", true, set("readonly", "module"), set());
        add("KEYS", false, set("readonly"), set("request_policy:all_shards", "nondeterministic_output_order"));
        add("LASTSAVE", false, set("loading", "stale", "fast"), set("nondeterministic_output"));
        add("LATENCY", false, set(), set());
        add("LATENCY", "DOCTOR", false, set("admin", "noscript", "loading", "stale"),
                set("nondeterministic_output", "request_policy:all_nodes", "response_policy:special"));
        add("LATENCY", "GRAPH", false, set("admin", "noscript", "loading", "stale"),
                set("nondeterministic_output", "request_policy:all_nodes", "response_policy:special"));
        add("LATENCY", "HELP", false, set("loading", "stale"), set());
        add("LATENCY", "HISTOGRAM", false, set("admin", "noscript", "loading", "stale"),
                set("nondeterministic_output", "request_policy:all_nodes", "response_policy:special"));
        add("LATENCY", "HISTORY", false, set("admin", "noscript", "loading", "stale"),
                set("nondeterministic_output", "request_policy:all_nodes", "response_policy:special"));
        add("LATENCY", "LATEST", false, set("admin", "noscript", "loading", "stale"),
                set("nondeterministic_output", "request_policy:all_nodes", "response_policy:special"));
        add("LATENCY", "RESET", false, set("admin", "noscript", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:agg_sum"));
        add("LCS", true, set("readonly"), set());
        add("LINDEX", true, set("readonly"), set());
        add("LINSERT", true, set("write", "denyoom"), set());
        add("LLEN", true, set("readonly", "fast"), set());
        add("LMOVE", true, set("write", "denyoom"), set());
        add("LMOVEM", true, set("write", "denyoom"), set());
        add("LMPOP", true, set("write", "movablekeys"), set());
        add("LOLWUT", false, set("readonly", "fast"), set());
        add("LPOP", true, set("write", "fast"), set());
        add("LPOS", true, set("readonly"), set());
        add("LPUSH", true, set("write", "denyoom", "fast"), set());
        add("LPUSHX", true, set("write", "denyoom", "fast"), set());
        add("LRANGE", true, set("readonly"), set());
        add("LREM", true, set("write"), set());
        add("LSET", true, set("write", "denyoom"), set());
        add("LTRIM", true, set("write"), set());
        add("MEMORY", false, set(), set());
        add("MEMORY", "DOCTOR", false, set(),
                set("nondeterministic_output", "request_policy:all_shards", "response_policy:special"));
        add("MEMORY", "HELP", false, set("loading", "stale"), set());
        add("MEMORY", "MALLOC-STATS", false, set(),
                set("nondeterministic_output", "request_policy:all_shards", "response_policy:special"));
        add("MEMORY", "PURGE", false, set(), set("request_policy:all_shards", "response_policy:all_succeeded"));
        add("MEMORY", "STATS", false, set(),
                set("nondeterministic_output", "request_policy:all_shards", "response_policy:special"));
        add("MEMORY", "USAGE", true, set("readonly"), set());
        add("MGET", true, set("readonly", "fast"), set("request_policy:multi_shard"));
        add("MIGRATE", true, set("write", "movablekeys"), set("nondeterministic_output"));
        add("MODULE", false, set(), set());
        add("MODULE", "HELP", false, set("loading", "stale"), set());
        add("MODULE", "LIST", false, set("admin", "noscript"), set("nondeterministic_output_order"));
        add("MODULE", "LOAD", false, set("admin", "noscript", "no_async_loading"), set());
        add("MODULE", "LOADEX", false, set("admin", "noscript", "no_async_loading"), set());
        add("MODULE", "UNLOAD", false, set("admin", "noscript", "no_async_loading"), set());
        add("MONITOR", false, set("admin", "noscript", "loading", "stale"), set());
        add("MOVE", true, set("write", "fast"), set());
        add("MSET", true, set("write", "denyoom"), set("request_policy:multi_shard", "response_policy:all_succeeded"));
        add("MSETEX", true, set("write", "denyoom", "movablekeys"),
                set("request_policy:multi_shard", "response_policy:all_succeeded"));
        add("MSETNX", true, set("write", "denyoom"), set());
        add("MULTI", false, set("noscript", "loading", "stale", "fast", "allow_busy"), set());
        add("OBJECT", false, set(), set());
        add("OBJECT", "ENCODING", true, set("readonly"), set("nondeterministic_output"));
        add("OBJECT", "FREQ", true, set("readonly"), set("nondeterministic_output"));
        add("OBJECT", "HELP", false, set("loading", "stale"), set());
        add("OBJECT", "IDLETIME", true, set("readonly"), set("nondeterministic_output"));
        add("OBJECT", "REFCOUNT", true, set("readonly"), set("nondeterministic_output"));
        add("PERSIST", true, set("write", "fast"), set());
        add("PEXPIRE", true, set("write", "fast"), set());
        add("PEXPIREAT", true, set("write", "fast"), set());
        add("PEXPIRETIME", true, set("readonly", "fast"), set());
        add("PFADD", true, set("write", "denyoom", "fast"), set());
        add("PFCOUNT", true, set("readonly"), set());
        add("PFDEBUG", true, set("write", "denyoom", "admin"), set());
        add("PFMERGE", true, set("write", "denyoom"), set());
        add("PFSELFTEST", false, set("admin"), set());
        add("PING", false, set("fast"), set("request_policy:all_shards", "response_policy:all_succeeded"));
        add("PSETEX", true, set("write", "denyoom"), set());
        add("PSUBSCRIBE", false, set("denyoom", "pubsub", "noscript", "loading", "stale"), set());
        add("PSYNC", false, set("admin", "noscript", "no_async_loading", "no_multi"), set());
        add("PTTL", true, set("readonly", "fast"), set("nondeterministic_output"));
        add("PUBLISH", false, set("pubsub", "loading", "stale", "fast"), set());
        add("PUBSUB", false, set(), set());
        add("PUBSUB", "CHANNELS", false, set("pubsub", "loading", "stale"), set());
        add("PUBSUB", "HELP", false, set("loading", "stale"), set());
        add("PUBSUB", "NUMPAT", false, set("pubsub", "loading", "stale"), set());
        add("PUBSUB", "NUMSUB", false, set("pubsub", "loading", "stale"), set());
        add("PUBSUB", "SHARDCHANNELS", false, set("pubsub", "loading", "stale"), set());
        add("PUBSUB", "SHARDNUMSUB", false, set("pubsub", "loading", "stale"), set());
        add("PUNSUBSCRIBE", false, set("pubsub", "noscript", "loading", "stale"), set());
        add("QUIT", false, set("noscript", "loading", "stale", "fast", "no_auth", "allow_busy"), set());
        add("RANDOMKEY", false, set("readonly"),
                set("request_policy:all_shards", "response_policy:special", "nondeterministic_output"));
        add("READONLY", false, set("loading", "stale", "fast"), set());
        add("READWRITE", false, set("loading", "stale", "fast"), set());
        add("RENAME", true, set("write"), set());
        add("RENAMENX", true, set("write", "fast"), set());
        add("REPLCONF", false, set("admin", "noscript", "loading", "stale", "allow_busy"), set());
        add("REPLICAOF", false, set("admin", "noscript", "stale", "no_async_loading"), set());
        add("RESET", false, set("noscript", "loading", "stale", "fast", "no_auth", "allow_busy"), set());
        add("RESTORE", true, set("write", "denyoom"), set());
        add("RESTORE-ASKING", true, set("write", "denyoom", "asking"), set());
        add("ROLE", false, set("noscript", "loading", "stale", "fast"), set());
        add("RPOP", true, set("write", "fast"), set());
        add("RPOPLPUSH", true, set("write", "denyoom"), set());
        add("RPUSH", true, set("write", "denyoom", "fast"), set());
        add("RPUSHX", true, set("write", "denyoom", "fast"), set());
        add("SADD", true, set("write", "denyoom", "fast"), set());
        add("SADDEX", true, set("write", "denyoom", "fast"), set());
        add("SAVE", false, set("admin", "noscript", "no_async_loading", "no_multi"), set());
        add("SCAN", false, set("readonly"),
                set("nondeterministic_output", "request_policy:special", "response_policy:special"));
        add("SCARD", true, set("readonly", "fast"), set());
        add("SCRIPT", false, set(), set());
        add("SCRIPT", "DEBUG", false, set("noscript"), set());
        add("SCRIPT", "EXISTS", false, set("noscript"), set("request_policy:all_shards", "response_policy:agg_logical_and"));
        add("SCRIPT", "FLUSH", false, set("noscript"), set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("SCRIPT", "HELP", false, set("loading", "stale"), set());
        add("SCRIPT", "KILL", false, set("noscript", "allow_busy"),
                set("request_policy:all_shards", "response_policy:one_succeeded"));
        add("SCRIPT", "LOAD", false, set("noscript", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("SDIFF", true, set("readonly"), set("nondeterministic_output_order"));
        add("SDIFFCARD", true, set("readonly", "movablekeys"), set());
        add("SDIFFSTORE", true, set("write", "denyoom"), set());
        add("SEARCH.CLUSTERINFO", false, set("readonly", "module", "noscript", "loading"), set("dont_cache"));
        add("SEARCH.CLUSTERREFRESH", false, set("readonly", "module", "noscript"), set("dont_cache"));
        add("SELECT", false, set("loading", "stale", "fast"), set());
        add("SET", true, set("write", "denyoom"), set());
        add("SETBIT", true, set("write", "denyoom"), set());
        add("SETEX", true, set("write", "denyoom"), set());
        add("SETNX", true, set("write", "denyoom", "fast"), set());
        add("SETRANGE", true, set("write", "denyoom"), set());
        add("SEXPIRE", true, set("write", "fast"), set());
        add("SEXPIREAT", true, set("write", "fast"), set());
        add("SEXPIRETIME", true, set("readonly", "fast"), set());
        add("SHUTDOWN", false, set("admin", "noscript", "loading", "stale", "no_multi", "allow_busy"), set());
        add("SINTER", true, set("readonly"), set("nondeterministic_output_order"));
        add("SINTERCARD", true, set("readonly", "movablekeys"), set());
        add("SINTERSTORE", true, set("write", "denyoom"), set());
        add("SISMEMBER", true, set("readonly", "fast"), set());
        add("SLAVEOF", false, set("admin", "noscript", "stale", "no_async_loading"), set());
        add("SLOWLOG", false, set(), set());
        add("SLOWLOG", "GET", false, set("admin", "loading", "stale"),
                set("request_policy:all_nodes", "nondeterministic_output"));
        add("SLOWLOG", "HELP", false, set("loading", "stale"), set());
        add("SLOWLOG", "LEN", false, set("admin", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:agg_sum", "nondeterministic_output"));
        add("SLOWLOG", "RESET", false, set("admin", "loading", "stale"),
                set("request_policy:all_nodes", "response_policy:all_succeeded"));
        add("SMEMBERS", true, set("readonly"), set("nondeterministic_output_order"));
        add("SMISMEMBER", true, set("readonly", "fast"), set());
        add("SMOVE", true, set("write", "fast"), set());
        add("SORT", true, set("write", "denyoom", "movablekeys"), set());
        add("SORT_RO", true, set("readonly", "movablekeys"), set());
        add("SPERSIST", true, set("write", "fast"), set());
        add("SPEXPIRE", true, set("write", "fast"), set());
        add("SPEXPIREAT", true, set("write", "fast"), set());
        add("SPEXPIRETIME", true, set("readonly", "fast"), set());
        add("SPOP", true, set("write", "fast"), set("nondeterministic_output"));
        add("SPTTL", true, set("readonly", "fast"), set("nondeterministic_output"));
        add("SPUBLISH", true, set("pubsub", "loading", "stale", "fast"), set());
        add("SRANDMEMBER", true, set("readonly"), set("nondeterministic_output"));
        add("SREM", true, set("write", "fast"), set());
        add("SSCAN", true, set("readonly"), set("nondeterministic_output"));
        add("SSUBSCRIBE", true, set("denyoom", "pubsub", "noscript", "loading", "stale"), set());
        add("STRLEN", true, set("readonly", "fast"), set());
        add("STTL", true, set("readonly", "fast"), set("nondeterministic_output"));
        add("SUBSCRIBE", false, set("denyoom", "pubsub", "noscript", "loading", "stale"), set());
        add("SUBSTR", true, set("readonly"), set());
        add("SUNION", true, set("readonly"), set("nondeterministic_output_order"));
        add("SUNIONCARD", true, set("readonly", "movablekeys"), set());
        add("SUNIONSTORE", true, set("write", "denyoom"), set());
        add("SUNSUBSCRIBE", true, set("pubsub", "noscript", "loading", "stale"), set());
        add("SWAPDB", false, set("write", "fast"), set());
        add("SYNC", false, set("admin", "noscript", "no_async_loading", "no_multi"), set());
        add("TDIGEST.ADD", true, set("write", "denyoom", "module"), set());
        add("TDIGEST.BYRANK", true, set("readonly", "module"), set());
        add("TDIGEST.BYREVRANK", true, set("readonly", "module"), set());
        add("TDIGEST.CDF", true, set("readonly", "module"), set());
        add("TDIGEST.CREATE", true, set("write", "denyoom", "module"), set());
        add("TDIGEST.INFO", true, set("readonly", "module"), set("dont_cache"));
        add("TDIGEST.MAX", true, set("readonly", "module"), set());
        add("TDIGEST.MERGE", true, set("write", "denyoom", "module", "movablekeys"), set());
        add("TDIGEST.MIN", true, set("readonly", "module"), set());
        add("TDIGEST.QUANTILE", true, set("readonly", "module"), set());
        add("TDIGEST.RANK", true, set("readonly", "module"), set());
        add("TDIGEST.RESET", true, set("write", "denyoom", "module"), set());
        add("TDIGEST.REVRANK", true, set("readonly", "module"), set());
        add("TDIGEST.TRIMMED_MEAN", true, set("readonly", "module"), set());
        add("TIME", false, set("loading", "stale", "fast"), set("nondeterministic_output"));
        add("TIMESERIES.CLUSTERSET", false, set("readonly", "module", "noscript"), set());
        add("TIMESERIES.REFRESHCLUSTER", false, set("readonly", "module", "noscript"), set());
        add("TOPK.ADD", true, set("write", "denyoom", "module"), set());
        add("TOPK.COUNT", true, set("readonly", "module"), set());
        add("TOPK.INCRBY", true, set("write", "denyoom", "module"), set());
        add("TOPK.INFO", true, set("readonly", "module"), set());
        add("TOPK.LIST", true, set("readonly", "module"), set());
        add("TOPK.QUERY", true, set("readonly", "module"), set());
        add("TOPK.RESERVE", true, set("write", "denyoom", "module"), set());
        add("TOUCH", true, set("readonly", "fast"), set("request_policy:multi_shard", "response_policy:agg_sum"));
        add("TRIMSLOTS", false, set("write"), set());
        add("TS.ADD", true, set("write", "denyoom", "module"), set());
        add("TS.ALTER", true, set("write", "denyoom", "module"), set());
        add("TS.CREATE", true, set("write", "denyoom", "module"), set());
        add("TS.CREATERULE", true, set("write", "module", "fast"), set());
        add("TS.DECRBY", true, set("write", "denyoom", "module"), set());
        add("TS.DEL", true, set("write", "module"), set());
        add("TS.DELETERULE", true, set("write", "module"), set());
        add("TS.GET", true, set("readonly", "module"), set());
        add("TS.INCRBY", true, set("write", "denyoom", "module"), set());
        add("TS.INFO", true, set("readonly", "module"), set("dont_cache"));
        add("TS.MADD", true, set("write", "denyoom", "module"), set());
        add("TS.MGET", false, set("readonly", "module"), set("dont_cache"));
        add("TS.MRANGE", false, set("readonly", "module"), set("dont_cache"));
        add("TS.MREVRANGE", false, set("readonly", "module"), set("dont_cache"));
        add("TS.NRANGE", true, set("readonly", "module", "movablekeys"), set());
        add("TS.NREVRANGE", true, set("readonly", "module", "movablekeys"), set());
        add("TS.QUERYINDEX", false, set("readonly", "module"), set("dont_cache"));
        add("TS.QUERYLABELS", false, set("readonly", "module"), set("dont_cache"));
        add("TS.RANGE", true, set("readonly", "module"), set());
        add("TS.READ", true, set("readonly", "module"), set("dont_cache"));
        add("TS.REVRANGE", true, set("readonly", "module"), set());
        add("TTL", true, set("readonly", "fast"), set("nondeterministic_output"));
        add("TYPE", true, set("readonly", "fast"), set());
        add("UNLINK", true, set("write", "fast"), set("request_policy:multi_shard", "response_policy:agg_sum"));
        add("UNSUBSCRIBE", false, set("pubsub", "noscript", "loading", "stale"), set());
        add("UNWATCH", false, set("noscript", "loading", "stale", "fast", "allow_busy"), set());
        add("VADD", true, set("write", "denyoom", "module"), set());
        add("VCARD", true, set("readonly", "module", "fast"), set());
        add("VDIM", true, set("readonly", "module", "fast"), set());
        add("VEMB", true, set("readonly", "module", "fast"), set());
        add("VGETATTR", true, set("readonly", "module", "fast"), set());
        add("VINFO", true, set("readonly", "module", "fast"), set());
        add("VISMEMBER", true, set("readonly", "module"), set());
        add("VLINKS", true, set("readonly", "module", "fast"), set());
        add("VRANDMEMBER", true, set("readonly", "module"), set());
        add("VRANGE", true, set("readonly", "module"), set());
        add("VREM", true, set("write", "module"), set());
        add("VSETATTR", true, set("write", "module", "fast"), set());
        add("VSIM", true, set("readonly", "module"), set());
        add("WAIT", false, set("blocking"), set("request_policy:all_shards", "response_policy:agg_min"));
        add("WAITAOF", false, set("blocking"), set("request_policy:all_shards", "response_policy:agg_min"));
        add("WATCH", true, set("noscript", "loading", "stale", "fast", "allow_busy"), set());
        add("XACK", true, set("write", "fast"), set());
        add("XACKDEL", true, set("write", "fast"), set());
        add("XADD", true, set("write", "denyoom", "fast"), set("nondeterministic_output"));
        add("XAUTOCLAIM", true, set("write", "fast"), set("nondeterministic_output"));
        add("XCFGSET", true, set("write", "fast"), set());
        add("XCLAIM", true, set("write", "fast"), set("nondeterministic_output"));
        add("XDEL", true, set("write", "fast"), set());
        add("XDELEX", true, set("write", "fast"), set());
        add("XGROUP", false, set(), set());
        add("XGROUP", "CREATE", true, set("write", "denyoom"), set());
        add("XGROUP", "CREATECONSUMER", true, set("write", "denyoom"), set());
        add("XGROUP", "DELCONSUMER", true, set("write"), set());
        add("XGROUP", "DESTROY", true, set("write"), set());
        add("XGROUP", "HELP", false, set("loading", "stale"), set());
        add("XGROUP", "SETID", true, set("write"), set());
        add("XIDMPRECORD", true, set("write", "denyoom", "fast"), set());
        add("XINFO", false, set(), set());
        add("XINFO", "CONSUMERS", true, set("readonly"), set("nondeterministic_output"));
        add("XINFO", "GROUPS", true, set("readonly"), set());
        add("XINFO", "HELP", false, set("loading", "stale"), set());
        add("XINFO", "STREAM", true, set("readonly"), set());
        add("XLEN", true, set("readonly", "fast"), set());
        add("XNACK", true, set("write", "fast"), set());
        add("XPENDING", true, set("readonly"), set("nondeterministic_output"));
        add("XRANGE", true, set("readonly"), set());
        add("XREAD", true, set("readonly", "blocking", "movablekeys"), set());
        add("XREADGROUP", true, set("write", "blocking", "movablekeys"), set());
        add("XREVRANGE", true, set("readonly"), set());
        add("XSETID", true, set("write", "denyoom", "fast"), set());
        add("XTRIM", true, set("write"), set("nondeterministic_output"));
        add("ZADD", true, set("write", "denyoom", "fast"), set());
        add("ZCARD", true, set("readonly", "fast"), set());
        add("ZCOUNT", true, set("readonly", "fast"), set());
        add("ZDIFF", true, set("readonly", "movablekeys"), set());
        add("ZDIFFSTORE", true, set("write", "denyoom", "movablekeys"), set());
        add("ZINCRBY", true, set("write", "denyoom", "fast"), set());
        add("ZINTER", true, set("readonly", "movablekeys"), set());
        add("ZINTERCARD", true, set("readonly", "movablekeys"), set());
        add("ZINTERSTORE", true, set("write", "denyoom", "movablekeys"), set());
        add("ZLEXCOUNT", true, set("readonly", "fast"), set());
        add("ZMOVE", true, set("write", "denyoom"), set());
        add("ZMOVEMEMBER", true, set("write", "denyoom"), set());
        add("ZMPOP", true, set("write", "movablekeys"), set());
        add("ZMSCORE", true, set("readonly", "fast"), set());
        add("ZPOPMAX", true, set("write", "fast"), set());
        add("ZPOPMIN", true, set("write", "fast"), set());
        add("ZRANDMEMBER", true, set("readonly"), set("nondeterministic_output"));
        add("ZRANGE", true, set("readonly"), set());
        add("ZRANGEBYLEX", true, set("readonly"), set());
        add("ZRANGEBYSCORE", true, set("readonly"), set());
        add("ZRANGESTORE", true, set("write", "denyoom"), set());
        add("ZRANK", true, set("readonly", "fast"), set());
        add("ZREM", true, set("write", "fast"), set());
        add("ZREMRANGEBYLEX", true, set("write"), set());
        add("ZREMRANGEBYRANK", true, set("write"), set());
        add("ZREMRANGEBYSCORE", true, set("write"), set());
        add("ZREVRANGE", true, set("readonly"), set());
        add("ZREVRANGEBYLEX", true, set("readonly"), set());
        add("ZREVRANGEBYSCORE", true, set("readonly"), set());
        add("ZREVRANK", true, set("readonly", "fast"), set());
        add("ZSCAN", true, set("readonly"), set("nondeterministic_output"));
        add("ZSCORE", true, set("readonly", "fast"), set());
        add("ZUNION", true, set("readonly", "movablekeys"), set());
        add("ZUNIONSTORE", true, set("write", "denyoom", "movablekeys"), set());
        add("_FT.CONFIG", false, set("readonly", "module"), set());
        add("_FT.CONFIG", "GET", false, set("readonly", "module"), set("dont_cache"));
        add("_FT.CONFIG", "HELP", false, set("readonly", "module"), set("dont_cache"));
        add("_FT.CONFIG", "SET", false, set("write", "module"), set("dont_cache"));
        add("_FT.DEBUG", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "BG_SCAN_CONTROLLER", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "CLEAR_PENDING_TOPOLOGY", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "COORD_THREADS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DELETE_LOCAL_COORD_CURSORS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DELETE_LOCAL_CURSORS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DISK_FLUSH", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DISK_FLUSH_NOWAIT", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DISK_IO_CONTROL", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DISK_LIVE_SNAPSHOTS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DISK_PAUSE_BG_WORK", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DISK_RESUME_BG_WORK", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DOCIDTOID", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DOCINFO", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_DELETED_IDS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_GEOMIDX", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_HNSW", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_INVIDX", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_NUMIDX", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_NUMIDXTREE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_PHONETIC_HASH", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_PREFIX_TRIE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_SCHEMA", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_SUFFIX_TRIE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_TAGIDX", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "DUMP_TERMS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "FORCE_PLAIN_HASH_NOTIFICATIONS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "FT.AGGREGATE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "FT.HYBRID", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "FT.PROFILE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "FT.SEARCH", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GC_CLEAN_NUMERIC", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GC_CONTINUE_SCHEDULE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GC_FORCEBGINVOKE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GC_FORCEINVOKE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GC_STOP_SCHEDULE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GC_TIMER_ARMS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GC_WAIT_FOR_JOBS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GET_HIDE_USER_DATA_FROM_LOGS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GET_MAX_DOC_ID", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "GIT_SHA", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "HASH_SUBKEY_NOTIFICATIONS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "HELP", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "IDTODOCID", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "INDEXER_SLEEP_BEFORE_YIELD_MICROS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "INDEXES", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "INFO", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "INFO_TAGIDX", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "INVIDX_SUMMARY", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "MOCK_REVALIDATE_TIMEOUT", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "NUMERIC_BUCKET_MAP", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "NUMIDX_SUMMARY", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "PAUSE_TOPOLOGY_UPDATER", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "QUERY_CONTROLLER", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "REGISTER_TEST_SCORERS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "RESUME_TOPOLOGY_UPDATER", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "SET_MAX_INDEXES", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "SET_MONITOR_EXPIRATION", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "SHARD_CONNECTION_STATES", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "SPEC_INVIDXES_INFO", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "TTL", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "TTL_EXPIRE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "TTL_PAUSE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "VECSIM_INFO", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "VECSIM_MOCK_TIMEOUT", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "VECSIM_RELABEL_SUPPORTED", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "WORKERS", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "YIELDS_COUNTER", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "_FT.AGGREGATE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "_FT.HYBRID", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "_FT.PROFILE", false, set("readonly", "module"), set());
        add("_FT.DEBUG", "_FT.SEARCH", false, set("readonly", "module"), set());
    }

}
