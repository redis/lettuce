package io.lettuce.test.resource;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.test.env.Endpoints;
import io.lettuce.test.settings.TestSettings;

/**
 * @author Mark Paluch
 * @author Hari Mani
 */
public class DefaultRedisClient {

    private static final DefaultRedisClient instance = new DefaultRedisClient();

    private final RedisClient redisClient;

    private DefaultRedisClient() {
        redisClient = RedisClient.create(redisUri());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> FastShutdown.shutdown(redisClient)));
    }

    /**
     * @return the {@link RedisURI} of the default test server, the same one the default client connects to.
     */
    public static RedisURI redisUri() {
        RedisURI.Builder builder = RedisURI.Builder.redis(TestSettings.host(), TestSettings.port());
        if (TestSettings.tls()) {
            builder.withSsl(true).withVerifyPeer(false);
        }
        Endpoints.Endpoint endpoint = TestSettings.endpoint();
        if (endpoint != null && endpoint.getPassword() != null && !endpoint.getPassword().isEmpty()) {
            builder.withAuthentication(TestSettings.username(), endpoint.getPassword());
        }
        return builder.build();
    }

    /**
     * Do not close the client.
     *
     * @return the default redis client for the tests.
     */
    public static RedisClient get() {
        return instance.redisClient;
    }

}
