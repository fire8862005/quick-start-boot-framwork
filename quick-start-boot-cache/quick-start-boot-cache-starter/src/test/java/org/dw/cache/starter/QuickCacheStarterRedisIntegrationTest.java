package org.dw.cache.starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.autoconfigure.QuickCacheAutoConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * 基于真实 Redis 的 starter 集成测试。
 */
@Testcontainers(disabledWithoutDocker = true)
class QuickCacheStarterRedisIntegrationTest {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.2.4-alpine"))
            .withExposedPorts(6379)
            .withStartupTimeout(Duration.ofSeconds(30));

    private static RedissonClient controlClient;

    @BeforeEach
    void resetRedis() {
        if (controlClient == null) {
            controlClient = Redisson.create(redisConfig());
        }
        controlClient.getKeys().flushdb();
    }

    @AfterAll
    static void closeControlClient() {
        if (controlClient != null) {
            controlClient.shutdown();
        }
    }

    @Test
    void shouldInvalidateOtherInstanceLocalCacheThroughRedisBus() {
        ApplicationContextRunner runnerA = runner("instance-a",
                "quick.cache.providers.redisson.invalidation-topic=quick-cache:invalidate:shared");
        ApplicationContextRunner runnerB = runner("instance-b",
                "quick.cache.providers.redisson.invalidation-topic=quick-cache:invalidate:shared");

        runnerA.run(contextA -> runnerB.run(contextB -> {
            SharedValueService serviceA = contextA.getBean(SharedValueService.class);
            SharedValueService serviceB = contextB.getBean(SharedValueService.class);

            assertThat(serviceA.find("42")).isEqualTo("value-42-v0");
            assertThat(serviceA.localInvocationCount()).isEqualTo(1);

            assertThat(serviceB.find("42")).isEqualTo("value-42-v0");
            assertThat(serviceB.localInvocationCount()).isEqualTo(0);

            assertThat(serviceA.update("42")).isEqualTo("value-42-v1");
            assertThat(awaitValue(() -> serviceB.find("42"), "value-42-v1")).isEqualTo("value-42-v1");
            assertThat(serviceB.localInvocationCount()).isEqualTo(0);
        }));
    }

    @Test
    void shouldReadLatestValueByVersionedKeyWithoutInvalidationBus() {
        ApplicationContextRunner runnerA = runner("instance-c",
                "quick.cache.policies.default.versioning-enabled=true",
                "quick.cache.policies.default.invalidation-enabled=false");
        ApplicationContextRunner runnerB = runner("instance-d",
                "quick.cache.policies.default.versioning-enabled=true",
                "quick.cache.policies.default.invalidation-enabled=false");

        runnerA.run(contextA -> runnerB.run(contextB -> {
            VersionedValueService serviceA = contextA.getBean(VersionedValueService.class);
            VersionedValueService serviceB = contextB.getBean(VersionedValueService.class);

            assertThat(serviceA.find("42")).isEqualTo("versioned-42-v0");
            assertThat(serviceB.find("42")).isEqualTo("versioned-42-v0");
            assertThat(serviceB.localInvocationCount()).isEqualTo(0);

            assertThat(serviceA.update("42")).isEqualTo("versioned-42-v1");
            assertThat(awaitValue(() -> serviceB.find("42"), "versioned-42-v1")).isEqualTo("versioned-42-v1");
            assertThat(serviceB.localInvocationCount()).isEqualTo(0);
        }));
    }

    private ApplicationContextRunner runner(String instanceId, String... extraProperties) {
        List<String> properties = new ArrayList<>();
        properties.add("quick.cache.instance-id=" + instanceId);
        properties.add("quick.cache.providers.local.type=caffeine");
        properties.add("quick.cache.providers.remote.type=redisson");
        properties.add("quick.cache.providers.redisson.invalidation-topic=quick-cache:invalidate:default");
        for (String extraProperty : extraProperties) {
            properties.add(extraProperty);
        }
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
                .withPropertyValues(properties.toArray(String[]::new))
                .withUserConfiguration(RedisBackedConfiguration.class);
    }

    private String awaitValue(Supplier<String> supplier, String expected) {
        long deadline = System.currentTimeMillis() + 5_000L;
        String current = null;
        while (System.currentTimeMillis() < deadline) {
            current = supplier.get();
            if (expected.equals(current)) {
                return current;
            }
            try {
                Thread.sleep(100L);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return current;
    }

    private static Config redisConfig() {
        Config config = new Config();
        config.useSingleServer()
                .setAddress("redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379));
        return config;
    }

    @Configuration(proxyBeanMethods = false)
    static class RedisBackedConfiguration {

        @Bean(destroyMethod = "shutdown")
        RedissonClient redissonClient() {
            return Redisson.create(redisConfig());
        }

        @Bean
        SharedValueService sharedValueService() {
            return new SharedValueService();
        }

        @Bean
        VersionedValueService versionedValueService() {
            return new VersionedValueService();
        }
    }

    @QuickCacheConfig(cacheName = "shared")
    static class SharedValueService {
        private final AtomicInteger findCounter = new AtomicInteger();

        @QuickCacheable(key = "#id")
        public String find(String id) {
            findCounter.incrementAndGet();
            return "value-" + id + "-v0";
        }

        @QuickCachePut(key = "#id")
        public String update(String id) {
            return "value-" + id + "-v1";
        }

        int localInvocationCount() {
            return findCounter.get();
        }
    }

    @QuickCacheConfig(cacheName = "versioned")
    static class VersionedValueService {
        private final AtomicInteger findCounter = new AtomicInteger();

        @QuickCacheable(key = "#id")
        public String find(String id) {
            findCounter.incrementAndGet();
            return "versioned-" + id + "-v0";
        }

        @QuickCachePut(key = "#id")
        public String update(String id) {
            return "versioned-" + id + "-v1";
        }

        int localInvocationCount() {
            return findCounter.get();
        }
    }
}
