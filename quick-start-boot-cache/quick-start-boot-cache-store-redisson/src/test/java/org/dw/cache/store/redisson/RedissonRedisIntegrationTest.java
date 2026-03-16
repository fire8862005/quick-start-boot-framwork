package org.dw.cache.store.redisson;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.port.CacheCodec;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * 基于真实 Redis 的 Redisson 集成测试。
 */
@Testcontainers(disabledWithoutDocker = true)
class RedissonRedisIntegrationTest {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.2.4-alpine"))
            .withExposedPorts(6379)
            .withStartupTimeout(Duration.ofSeconds(30));

    private static final CacheCodec TEST_CODEC = new CacheCodec() {
        private final ObjectMapper objectMapper = new ObjectMapper();

        @Override
        public byte[] encode(CacheEntry entry) {
            try {
                return objectMapper.writeValueAsBytes(entry.getValue());
            } catch (IOException ioException) {
                throw new IllegalStateException(ioException);
            }
        }

        @Override
        public CacheEntry decode(byte[] bytes, Class<?> valueType) {
            try {
                Object value = objectMapper.readValue(bytes, valueType);
                return CacheEntry.of(value);
            } catch (IOException ioException) {
                throw new IllegalStateException(ioException);
            }
        }
    };

    private static RedissonClient client;

    @BeforeEach
    void setUp() {
        if (client == null) {
            client = Redisson.create(redisConfig());
        }
        client.getKeys().flushdb();
    }

    @AfterAll
    static void tearDown() {
        if (client != null) {
            client.shutdown();
        }
    }

    @Test
    void shouldPersistReadAndEvictAgainstRealRedis() {
        RedissonCacheStore store = new RedissonCacheStore(client, TEST_CODEC);

        store.put("user::1", CacheEntry.of("payload"), Duration.ofSeconds(30));

        assertThat(store.get("user::1", String.class)).map(value -> value.entry().getValue()).contains("payload");

        store.evict("user::1");

        assertThat(store.get("user::1", String.class)).isEmpty();
    }

    @Test
    void shouldCoordinateLockVersionAndInvalidationAgainstRealRedis() throws Exception {
        RedissonCacheLockService lockService = new RedissonCacheLockService(client);
        RedissonCacheVersionService versionService = new RedissonCacheVersionService(client);
        RedissonCacheInvalidationBus invalidationBus = new RedissonCacheInvalidationBus(client, "quick-cache:invalidate:test");
        RedissonClient anotherClient = Redisson.create(redisConfig());
        RedissonCacheLockService competingLockService = new RedissonCacheLockService(anotherClient);

        try {
            var token = lockService.tryLock("user::1", Duration.ofMillis(100), Duration.ofSeconds(3));
            assertThat(token).isPresent();
            try {
                assertThat(competingLockService.tryLock("user::1", Duration.ofMillis(100), Duration.ofSeconds(1))).isEmpty();
            } finally {
                token.orElseThrow().close();
            }

            assertThat(versionService.currentVersion("user", "1")).isEqualTo("");
            assertThat(versionService.nextVersion("user", "1")).isEqualTo("1");
            assertThat(versionService.currentVersion("user", "1")).isEqualTo("1");

            CountDownLatch latch = new CountDownLatch(1);
            CacheInvalidationEvent event = new CacheInvalidationEvent("instance-a", "user", "user::1");
            invalidationBus.addListener(received -> {
                if (event.equals(received)) {
                    latch.countDown();
                }
            });

            invalidationBus.publish(event);

            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } finally {
            anotherClient.shutdown();
        }
    }

    private static Config redisConfig() {
        Config config = new Config();
        config.useSingleServer()
                .setAddress("redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379));
        return config;
    }
}
