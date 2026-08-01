package org.dw.cache.starter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.function.Supplier;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheGetRequest;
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

    static {
        // Docker 29 已不接受 docker-java 旧默认 API；显式使用仍受支持的 1.44，确保集成测试不会被误判为无 Docker。
        System.setProperty("api.version", "1.44");
    }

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
    void shouldLoadOnlyOnceAcrossTwoInstancesOnConcurrentMiss() {
        ApplicationContextRunner runnerA = runner("instance-c",
                "quick.cache.providers.redisson.invalidation-topic=quick-cache:invalidate:concurrent");
        ApplicationContextRunner runnerB = runner("instance-d",
                "quick.cache.providers.redisson.invalidation-topic=quick-cache:invalidate:concurrent");

        runnerA.run(contextA -> runnerB.run(contextB -> {
            ConcurrentValueService.reset();
            ConcurrentValueService serviceA = contextA.getBean(ConcurrentValueService.class);
            ConcurrentValueService serviceB = contextB.getBean(ConcurrentValueService.class);
            var executor = Executors.newFixedThreadPool(2);
            try {
                var first = executor.submit(() -> serviceA.find("42"));
                var second = executor.submit(() -> serviceB.find("42"));

                assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo("shared-42");
                assertThat(second.get(5, TimeUnit.SECONDS)).isEqualTo("shared-42");
                assertThat(ConcurrentValueService.totalInvocationCount()).isEqualTo(1);
            }
            catch (Exception exception) {
                throw new AssertionError(exception);
            }
            finally {
                executor.shutdownNow();
            }
        }));
    }

    @Test
    void explicitWriteShouldWinAgainstSlowLoad() {
        ApplicationContextRunner runnerA = runner("instance-write-a");
        ApplicationContextRunner runnerB = runner("instance-write-b");
        runnerA.run(contextA -> runnerB.run(contextB -> {
            RaceValueService.reset();
            RaceValueService serviceA = contextA.getBean(RaceValueService.class);
            RaceValueService serviceB = contextB.getBean(RaceValueService.class);
            var executor = Executors.newFixedThreadPool(2);
            try {
                Future<String> loading = executor.submit(() -> serviceA.find("42"));
                assertThat(RaceValueService.awaitLoadStarted()).isTrue();
                Future<String> writing = executor.submit(() -> serviceB.update("42"));
                RaceValueService.releaseLoad();

                assertThat(loading.get(5, TimeUnit.SECONDS)).isEqualTo("old-42");
                assertThat(writing.get(5, TimeUnit.SECONDS)).isEqualTo("new-42");
                assertThat(serviceA.find("42")).isEqualTo("new-42");
            }
            catch (Exception exception) {
                throw new AssertionError(exception);
            }
            finally {
                executor.shutdownNow();
            }
        }));
    }

    @Test
    void deleteShouldRemoveValueWrittenBySlowLoad() {
        ApplicationContextRunner runnerA = runner("instance-delete-a");
        ApplicationContextRunner runnerB = runner("instance-delete-b");
        runnerA.run(contextA -> runnerB.run(contextB -> {
            RaceValueService.reset();
            RaceValueService serviceA = contextA.getBean(RaceValueService.class);
            RaceValueService serviceB = contextB.getBean(RaceValueService.class);
            var executor = Executors.newFixedThreadPool(2);
            try {
                Future<String> loading = executor.submit(() -> serviceA.find("43"));
                assertThat(RaceValueService.awaitLoadStarted()).isTrue();
                Future<Void> deleting = executor.submit(() -> {
                    serviceB.delete("43");
                    return null;
                });
                RaceValueService.releaseLoad();
                assertThat(loading.get(5, TimeUnit.SECONDS)).isEqualTo("old-43");
                deleting.get(5, TimeUnit.SECONDS);

                QuickCacheGateway gateway = contextA.getBean(QuickCacheGateway.class);
                assertThat(gateway.get(new QuickCacheGetRequest<>(new CacheKey("race", "43"), "default",
                        CacheValueType.of(String.class))))
                    .isEmpty();
            }
            catch (Exception exception) {
                throw new AssertionError(exception);
            }
            finally {
                executor.shutdownNow();
            }
        }));
    }

    private ApplicationContextRunner runner(String instanceId, String... extraProperties) {
        List<String> properties = new ArrayList<>();
        properties.add("quick.cache.instance-id=" + instanceId);
        properties.add("quick.cache.providers.local.type=caffeine");
        properties.add("quick.cache.providers.remote.type=redisson");
        properties.add("quick.cache.providers.redisson.invalidation-topic=quick-cache:invalidate:default");
        properties.add("quick.cache.policies.default.remote-enabled=true");
        properties.add("quick.cache.policies.default.invalidation-enabled=true");
        properties.add("quick.cache.policies.default.lease-acquire-timeout=5s");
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
            }
            catch (InterruptedException interruptedException) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return current;
    }

    private static Config redisConfig() {
        Config config = new Config();
        config.useSingleServer().setAddress("redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379));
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
        ConcurrentValueService concurrentValueService() {
            return new ConcurrentValueService();
        }

        @Bean
        RaceValueService raceValueService() {
            return new RaceValueService();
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

    @QuickCacheConfig(cacheName = "concurrent")
    static class ConcurrentValueService {

        private static final AtomicInteger FIND_COUNTER = new AtomicInteger();

        @QuickCacheable(key = "#id")
        public String find(String id) {
            FIND_COUNTER.incrementAndGet();
            try {
                Thread.sleep(200L);
            }
            catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            return "shared-" + id;
        }

        static void reset() {
            FIND_COUNTER.set(0);
        }

        static int totalInvocationCount() {
            return FIND_COUNTER.get();
        }

    }

    @QuickCacheConfig(cacheName = "race")
    static class RaceValueService {

        private static volatile CountDownLatch loadStarted;

        private static volatile CountDownLatch releaseLoad;

        static void reset() {
            loadStarted = new CountDownLatch(1);
            releaseLoad = new CountDownLatch(1);
        }

        static boolean awaitLoadStarted() throws InterruptedException {
            return loadStarted.await(2, TimeUnit.SECONDS);
        }

        static void releaseLoad() {
            releaseLoad.countDown();
        }

        @QuickCacheable(key = "#id")
        public String find(String id) {
            loadStarted.countDown();
            try {
                releaseLoad.await(2, TimeUnit.SECONDS);
            }
            catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            return "old-" + id;
        }

        @QuickCachePut(key = "#id")
        public String update(String id) {
            return "new-" + id;
        }

        @QuickCacheEvict(key = "#id")
        public void delete(String id) {
        }

    }

}
