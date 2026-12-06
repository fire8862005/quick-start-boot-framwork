package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.gateway.CacheableExecutionSupport;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheValueLoader;
import org.dw.cache.core.DefaultQuickCacheGateway;
import org.dw.cache.reactive.QuickReactiveCacheGateway;
import org.dw.cache.reactive.ReactiveCacheValueLoader;
import org.dw.cache.reactive.ReactiveCacheableExecutionSupport;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.publisher.Mono;

/**
 * Batch 2 验收测试：自定义 Gateway 接口装配、豁免默认端口校验、显式扩展 SPI 与未实现扩展时 fail-fast。
 */
class QuickCacheCustomGatewayAndSpiContractTest {

    @Test
    void shouldRouteAnnotatedCallsToCustomBasicGatewayAndExemptDefaultRemoteValidation() {
        BasicCustomSyncGateway customGateway = new BasicCustomSyncGateway();

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(QuickCacheGateway.class, () -> customGateway)
            .withUserConfiguration(BasicServiceConfig.class)
            .withPropertyValues("quick.cache.policies.default.remote-enabled=true",
                    "quick.cache.policies.default.invalidation-enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).doesNotHaveBean(DefaultQuickCacheGateway.class);

                BasicService service = context.getBean(BasicService.class);
                assertThat(service.find("1")).isEqualTo("v-1");
                assertThat(service.find("1")).isEqualTo("v-1");
                assertThat(service.loadCount()).isEqualTo(1);
                assertThat(customGateway.loadCalls).hasValue(2);

                service.put("1", "updated-1");
                assertThat(service.find("1")).isEqualTo("updated-1");
                assertThat(customGateway.putCalls).hasValue(1);

                service.evict("1");
                assertThat(customGateway.evictCalls).hasValue(1);
                assertThat(service.find("1")).isEqualTo("v-1");
                assertThat(service.loadCount()).isEqualTo(2);

                assertThatThrownBy(() -> service.fail("boom")).isInstanceOf(IllegalStateException.class)
                    .hasMessage("boom");

                var pool = Executors.newFixedThreadPool(2);
                try {
                    CountDownLatch gate = new CountDownLatch(1);
                    Future<String> f1 = pool.submit(() -> {
                        gate.await(1, TimeUnit.SECONDS);
                        return service.find("concurrent");
                    });
                    Future<String> f2 = pool.submit(() -> {
                        gate.await(1, TimeUnit.SECONDS);
                        return service.find("concurrent");
                    });
                    gate.countDown();
                    assertThat(f1.get(2, TimeUnit.SECONDS)).isEqualTo("v-concurrent");
                    assertThat(f2.get(2, TimeUnit.SECONDS)).isEqualTo("v-concurrent");
                }
                finally {
                    pool.shutdownNow();
                }
            });
    }

    @Test
    void shouldFailFastAtStartupWhenCustomBasicGatewayUsedWithUnlessOrLogicalExpiry() {
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(QuickCacheGateway.class, BasicCustomSyncGateway::new)
            .withUserConfiguration(UnlessServiceConfig.class)
            .run(context -> {
                assertThat(context.getStartupFailure()).isNotNull();
                assertThat(context.getStartupFailure()).isInstanceOf(CacheConfigurationException.class);
            });

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(QuickCacheGateway.class, BasicCustomSyncGateway::new)
            .withPropertyValues("quick.cache.policies.default.logical-expire-after=10s")
            .withUserConfiguration(BasicServiceConfig.class)
            .run(context -> {
                assertThat(context.getStartupFailure()).isNotNull();
                assertThat(context.getStartupFailure()).isInstanceOf(CacheConfigurationException.class);
            });
    }

    @Test
    void shouldSupportUnlessWhenCustomGatewayImplementsExecutionSupportSpi() {
        FullCustomSyncGateway fullGateway = new FullCustomSyncGateway();

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(QuickCacheGateway.class, () -> fullGateway)
            .withUserConfiguration(UnlessServiceConfig.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                UnlessService service = context.getBean(UnlessService.class);
                assertThat(service.find("skip")).isEqualTo("skip");
                assertThat(service.find("skip")).isEqualTo("skip");
                assertThat(service.loads()).isEqualTo(2);

                assertThat(service.find("keep")).isEqualTo("keep");
                assertThat(service.find("keep")).isEqualTo("keep");
                assertThat(service.loads()).isEqualTo(3);
            });
    }

    @Test
    void shouldFailFastAtStartupForReactiveUnlessWithoutExecutionSupportSpiAndSucceedWithSpi() {
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(QuickReactiveCacheGateway.class, BasicCustomReactiveGateway::new)
            .withUserConfiguration(ReactiveUnlessConfig.class)
            .run(context -> {
                assertThat(context.getStartupFailure()).isNotNull();
                assertThat(context.getStartupFailure()).isInstanceOf(CacheConfigurationException.class);
            });

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(QuickReactiveCacheGateway.class, FullCustomReactiveGateway::new)
            .withUserConfiguration(ReactiveUnlessConfig.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                ReactiveUnlessService service = context.getBean(ReactiveUnlessService.class);
                assertThat(service.find("skip").block()).isEqualTo("skip");
                assertThat(service.find("skip").block()).isEqualTo("skip");
                assertThat(service.loads()).isEqualTo(2);
            });
    }

    @Configuration(proxyBeanMethods = false)
    static class BasicServiceConfig {

        @Bean
        BasicService basicService() {
            return new BasicService();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class UnlessServiceConfig {

        @Bean
        UnlessService unlessService() {
            return new UnlessService();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class ReactiveUnlessConfig {

        @Bean
        ReactiveUnlessService reactiveUnlessService() {
            return new ReactiveUnlessService();
        }

    }

    @QuickCacheConfig(cacheName = "custom-basic")
    static class BasicService {

        private final AtomicInteger loads = new AtomicInteger();

        @QuickCacheable(key = "#id")
        public String find(String id) {
            loads.incrementAndGet();
            return "v-" + id;
        }

        @QuickCacheable(key = "'err:' + #msg")
        public String fail(String msg) {
            throw new IllegalStateException(msg);
        }

        @QuickCachePut(key = "#id")
        public String put(String id, String value) {
            return value;
        }

        @QuickCacheEvict(key = "#id")
        public void evict(String id) {
        }

        int loadCount() {
            return loads.get();
        }

    }

    @QuickCacheConfig(cacheName = "custom-unless")
    static class UnlessService {

        private final AtomicInteger loads = new AtomicInteger();

        @QuickCacheable(key = "#val", unless = "#result.equals('skip')")
        public String find(String val) {
            loads.incrementAndGet();
            return val;
        }

        int loads() {
            return loads.get();
        }

    }

    @QuickCacheConfig(cacheName = "custom-reactive-unless")
    static class ReactiveUnlessService {

        private final AtomicInteger loads = new AtomicInteger();

        @QuickCacheable(key = "#val", unless = "#result.equals('skip')")
        public Mono<String> find(String val) {
            return Mono.fromSupplier(() -> {
                loads.incrementAndGet();
                return val;
            });
        }

        int loads() {
            return loads.get();
        }

    }

    static class BasicCustomSyncGateway implements QuickCacheGateway {

        final Map<String, Object> store = new ConcurrentHashMap<>();

        final AtomicInteger loadCalls = new AtomicInteger();

        final AtomicInteger putCalls = new AtomicInteger();

        final AtomicInteger evictCalls = new AtomicInteger();

        @Override
        @SuppressWarnings("unchecked")
        public <T> Optional<T> get(QuickCacheGetRequest<T> request) {
            return Optional.ofNullable((T) store.get(request.cacheKey().toStorageKey()));
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getOrLoad(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader) {
            loadCalls.incrementAndGet();
            return (T) store.computeIfAbsent(request.cacheKey().toStorageKey(), ignored -> loader.load());
        }

        @Override
        public <T> void put(QuickCachePutRequest<T> request) {
            putCalls.incrementAndGet();
            store.put(request.cacheKey().toStorageKey(), request.value());
        }

        @Override
        public void evict(QuickCacheEvictRequest request) {
            evictCalls.incrementAndGet();
            store.remove(request.cacheKey().toStorageKey());
        }

    }

    static class FullCustomSyncGateway extends BasicCustomSyncGateway implements CacheableExecutionSupport {

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getOrLoad(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader,
                CacheValueLoader<T> refreshLoader, Predicate<T> cacheDecision) {
            String key = request.cacheKey().toStorageKey();
            if (store.containsKey(key)) {
                return (T) store.get(key);
            }
            T value = loader.load();
            if (cacheDecision.test(value)) {
                store.put(key, value);
            }
            return value;
        }

    }

    static class BasicCustomReactiveGateway implements QuickReactiveCacheGateway {

        final Map<String, Object> store = new ConcurrentHashMap<>();

        @Override
        @SuppressWarnings("unchecked")
        public <T> Mono<T> get(QuickCacheGetRequest<T> request) {
            return Mono.justOrEmpty((T) store.get(request.cacheKey().toStorageKey()));
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader) {
            return Mono.defer(() -> {
                String key = request.cacheKey().toStorageKey();
                if (store.containsKey(key)) {
                    return Mono.just((T) store.get(key));
                }
                return loader.load().doOnNext(value -> store.put(key, value));
            });
        }

        @Override
        public <T> Mono<Void> put(QuickCachePutRequest<T> request) {
            return Mono.fromRunnable(() -> store.put(request.cacheKey().toStorageKey(), request.value()));
        }

        @Override
        public Mono<Void> evict(QuickCacheEvictRequest request) {
            return Mono.fromRunnable(() -> store.remove(request.cacheKey().toStorageKey()));
        }

    }

    static class FullCustomReactiveGateway extends BasicCustomReactiveGateway
            implements ReactiveCacheableExecutionSupport {

        @Override
        @SuppressWarnings("unchecked")
        public <T> Mono<T> getOrLoad(QuickCacheLoadRequest<T> request, ReactiveCacheValueLoader<T> loader,
                ReactiveCacheValueLoader<T> refreshLoader, Predicate<T> cacheDecision) {
            return Mono.defer(() -> {
                String key = request.cacheKey().toStorageKey();
                if (store.containsKey(key)) {
                    return Mono.just((T) store.get(key));
                }
                return loader.load().doOnNext(value -> {
                    if (cacheDecision.test(value)) {
                        store.put(key, value);
                    }
                });
            });
        }

    }

}
