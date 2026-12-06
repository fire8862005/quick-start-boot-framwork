package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.concurrent.atomic.AtomicInteger;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.port.CacheRefreshWindow;
import org.dw.cache.api.port.LocalCacheStore;
import org.dw.cache.api.port.RemoteCacheStore;
import org.dw.cache.autoconfigure.support.NoopCacheGuard;
import org.dw.cache.core.guard.CacheGuard;
import org.dw.cache.core.support.InMemoryRefreshWindow;
import org.junit.jupiter.api.Test;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Batch 2 字节码隔离与按需装配验收测试：覆盖 quick.cache.enabled=false 全切片退让、单缺及多依赖组合缺失。
 */
class QuickCacheAutoConfigurationIsolationTest {

    @Test
    void shouldBackOffAllAutoConfigurationSlicesWhenDisabled() {
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
            .withPropertyValues("quick.cache.enabled=false")
            .run(context -> {
                assertThat(context).doesNotHaveBean(QuickCacheGateway.class);
                assertThat(context).doesNotHaveBean(QuickAsyncCacheGateway.class);
                assertThat(context).doesNotHaveBean(LocalCacheStore.class);
                assertThat(context).doesNotHaveBean(RemoteCacheStore.class);
                assertThat(context).doesNotHaveBean(CacheGuard.class);
                assertThat(context).doesNotHaveBean(QuickCacheAspect.class);
                assertThat(context).doesNotHaveBean(QuickCacheAnnotationValidator.class);
                assertThat(context).doesNotHaveBean(QuickCacheCoreConfigurationValidator.class);
                assertThat(context).doesNotHaveBean("quickCacheScheduler");
                assertThat(context).doesNotHaveBean("quickCacheLoadExecutorService");
                assertThat(context).doesNotHaveBean("quickCacheCoreRuntimeMetricsBinder");
            });
    }

    @Test
    void shouldLoadCoreAnnotationValidatorAndMetricsSafelyWithoutReactor() {
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withClassLoader(new FilteredClassLoader("reactor.core", "org.dw.cache.reactive"))
            .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
            .withUserConfiguration(SyncAnnotatedConfig.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(QuickCacheGateway.class);
                assertThat(context).hasSingleBean(QuickCacheAnnotationValidator.class);
                assertThat(context).hasBean("quickCacheCoreRuntimeMetricsBinder");
                assertThat(context).hasBean("quickCacheCaffeineRuntimeMetricsBinder");
                assertThat(context).doesNotHaveBean("quickCacheReactiveRuntimeMetricsBinder");
                assertThat(context).doesNotHaveBean("reactiveGateway");
                assertThat(context).doesNotHaveBean("reactiveAdapter");

                SyncService service = context.getBean(SyncService.class);
                assertThat(service.find("1")).isEqualTo("sync-1");
                assertThat(service.find("1")).isEqualTo("sync-1");
                assertThat(service.loads()).isEqualTo(1);
            });
    }

    @Test
    void shouldStartPureLocalModeWithoutRedissonReactorMicrometerOrResilience4j() {
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withClassLoader(new FilteredClassLoader("org.redisson", "org.dw.cache.store.redisson", "reactor.core",
                    "org.dw.cache.reactive", "io.micrometer", "io.github.resilience4j"))
            .withUserConfiguration(SyncAnnotatedConfig.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(QuickCacheGateway.class);
                assertThat(context).hasSingleBean(LocalCacheStore.class);
                assertThat(context).doesNotHaveBean(RemoteCacheStore.class);
                assertThat(context.getBean(CacheGuard.class)).isInstanceOf(NoopCacheGuard.class);

                SyncService service = context.getBean(SyncService.class);
                assertThat(service.find("2")).isEqualTo("sync-2");
                assertThat(service.find("2")).isEqualTo("sync-2");
                assertThat(service.loads()).isEqualTo(1);
            });
    }

    @Test
    void shouldStartPureRemoteModeWithoutCaffeineReactorOrMicrometer() {
        RedissonClient client = mock(RedissonClient.class);
        @SuppressWarnings("unchecked")
        RTopic topic = mock(RTopic.class);
        when(client.getTopic(org.mockito.ArgumentMatchers.anyString())).thenReturn(topic);

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withClassLoader(new FilteredClassLoader("com.github.benmanes.caffeine", "org.dw.cache.store.caffeine",
                    "reactor.core", "org.dw.cache.reactive", "io.micrometer"))
            .withBean(RedissonClient.class, () -> client)
            .withPropertyValues("quick.cache.policies.default.local-enabled=false",
                    "quick.cache.policies.default.remote-enabled=true",
                    "quick.cache.policies.default.invalidation-enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(LocalCacheStore.class);
                assertThat(context).hasSingleBean(RemoteCacheStore.class);
                assertThat(context.getBean(CacheRefreshWindow.class)).isInstanceOf(InMemoryRefreshWindow.class);
            });
    }

    @Test
    void shouldBackOffReactiveAutoConfigurationWhenReactorPresentButQuickCacheReactiveAbsent() {
        RedissonClient client = mock(RedissonClient.class);
        @SuppressWarnings("unchecked")
        RTopic topic = mock(RTopic.class);
        when(client.getTopic(org.mockito.ArgumentMatchers.anyString())).thenReturn(topic);

        // 模拟仅引入 quick-start-boot-cache-redisson-starter：上游 redisson 传递携带 reactor-core，但不含
        // org.dw.cache.reactive
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withClassLoader(new FilteredClassLoader("org.dw.cache.reactive", "com.github.benmanes.caffeine",
                    "org.dw.cache.store.caffeine"))
            .withBean(RedissonClient.class, () -> client)
            .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
            .withUserConfiguration(SyncAnnotatedConfig.class)
            .withPropertyValues("quick.cache.policies.default.local-enabled=false",
                    "quick.cache.policies.default.remote-enabled=true",
                    "quick.cache.policies.default.invalidation-enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(QuickCacheGateway.class);
                assertThat(context).hasSingleBean(RemoteCacheStore.class);
                assertThat(context).hasBean("quickCacheCoreRuntimeMetricsBinder");
                assertThat(context).doesNotHaveBean("reactiveGateway");
                assertThat(context).doesNotHaveBean("reactiveAdapter");
                assertThat(context).doesNotHaveBean("quickCacheReactiveRuntimeMetricsBinder");
            });
    }

    @Configuration(proxyBeanMethods = false)
    static class SyncAnnotatedConfig {

        @Bean
        SyncService syncService() {
            return new SyncService();
        }

    }

    @QuickCacheConfig(cacheName = "iso-sync")
    public static class SyncService {

        private final AtomicInteger counter = new AtomicInteger();

        @QuickCacheable(key = "#id")
        public String find(String id) {
            counter.incrementAndGet();
            return "sync-" + id;
        }

        public int loads() {
            return counter.get();
        }

    }

}
