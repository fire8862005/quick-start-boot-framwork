package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheValueLoader;
import org.dw.cache.api.port.RemoteCacheStore;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.core.CacheRemoteCapabilityDescriptor;
import org.dw.cache.reactive.QuickReactiveCacheGateway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.publisher.Mono;

/**
 * Batch 2 端口识别与正交校验验收测试（P1-1、P2）： - 容器不注册 Noop 远程端口或失效总线 Bean； -
 * 策略存在且至少存在一种真实远程端口时，启动不误杀未使用模型； - 程序化访问缺端口模型在入口立即 fail-fast； -
 * 注解静态绑定缺端口模型，或全局无任何远程端口时启动期 fail-fast。
 */
class QuickCacheRemotePortValidationContractTest {

    @Test
    void shouldFailStartupWhenRemotePolicyConfiguredWithoutAnyRemoteStoreOrCustomGateway() {
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withPropertyValues("quick.cache.policies.cluster.remote-enabled=true",
                    "quick.cache.policies.cluster.local-enabled=false")
            .run(context -> {
                assertThat(context.getStartupFailure()).isNotNull();
                assertThat(context.getStartupFailure()).isInstanceOf(CacheConfigurationException.class);
            });
    }

    @Test
    void shouldNotRegisterNoopRemotePortBeansAndAllowUnusedModelsWhileFailingFastOnProgrammaticCall() {
        InMemoryRemoteStore customSyncRemote = new InMemoryRemoteStore();

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(RemoteCacheStore.class, () -> customSyncRemote)
            .withPropertyValues("quick.cache.policies.cluster.remote-enabled=true",
                    "quick.cache.policies.cluster.local-enabled=false",
                    "quick.cache.policies.cluster.invalidation-enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(RemoteCacheStore.class);
                assertThat(context).doesNotHaveBean(CacheInvalidationBus.class);

                // 同步编程式调用正常使用自定义真实远程端口
                QuickCacheGateway syncGateway = context.getBean(QuickCacheGateway.class);
                String loaded = syncGateway.getOrLoad(new QuickCacheLoadRequest<>(new CacheKey("orders", "1"),
                        "cluster", CacheValueType.of(String.class)), () -> "sync-remote-1");
                assertThat(loaded).isEqualTo("sync-remote-1");
                assertThat(syncGateway
                    .get(new QuickCacheGetRequest<>(new CacheKey("orders", "1"), "cluster",
                            CacheValueType.of(String.class)))
                    .orElse(null)).isEqualTo("sync-remote-1");

                // 程序化调用缺少 AsyncCacheStore 的异步网关 -> 入口立即 fail-fast
                QuickAsyncCacheGateway asyncGateway = context.getBean(QuickAsyncCacheGateway.class);
                assertThatThrownBy(() -> asyncGateway
                    .get(new QuickCacheGetRequest<>(new CacheKey("orders", "1"), "cluster",
                            CacheValueType.of(String.class)))
                    .toCompletableFuture()
                    .get(1, TimeUnit.SECONDS)).hasCauseInstanceOf(CacheConfigurationException.class);

                // 程序化调用缺少 ReactiveCacheStore 的响应式网关 -> 入口立即 fail-fast
                QuickReactiveCacheGateway reactiveGateway = context.getBean(QuickReactiveCacheGateway.class);
                assertThatThrownBy(() -> reactiveGateway
                    .get(new QuickCacheGetRequest<>(new CacheKey("orders", "1"), "cluster",
                            CacheValueType.of(String.class)))
                    .block()).isInstanceOf(CacheConfigurationException.class);
            });
    }

    @Test
    void shouldFailStartupWhenAnnotationStaticallyBindsToModelMissingRemotePort() {
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(RemoteCacheStore.class, InMemoryRemoteStore::new)
            .withUserConfiguration(AsyncRemoteServiceConfig.class)
            .withPropertyValues("quick.cache.policies.cluster.remote-enabled=true",
                    "quick.cache.policies.cluster.local-enabled=false")
            .run(context -> {
                assertThat(context.getStartupFailure()).isNotNull();
                assertThat(context.getStartupFailure()).isInstanceOf(CacheConfigurationException.class);
            });

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(RemoteCacheStore.class, InMemoryRemoteStore::new)
            .withUserConfiguration(ReactiveRemoteServiceConfig.class)
            .withPropertyValues("quick.cache.policies.cluster.remote-enabled=true",
                    "quick.cache.policies.cluster.local-enabled=false")
            .run(context -> {
                assertThat(context.getStartupFailure()).isNotNull();
                assertThat(context.getStartupFailure()).isInstanceOf(CacheConfigurationException.class);
            });
    }

    @Test
    void shouldFailValidationWhenNoSingleModelSatisfiesBothRemoteStoreAndInvalidationBus() {
        QuickCacheProperties properties = new QuickCacheProperties();
        QuickCacheProperties.PolicyProperties cluster = new QuickCacheProperties.PolicyProperties();
        cluster.setRemoteEnabled(true);
        cluster.setInvalidationEnabled(true);
        properties.getPolicies().put("cluster", cluster);

        // Sync 只有远程存储没有失效总线，Async 只有失效总线没有远程存储 -> 没有任何单个模型能完整承载 cluster 策略
        QuickCacheCoreConfigurationValidator validator = new QuickCacheCoreConfigurationValidator(properties,
                List.of(new CacheRemoteCapabilityDescriptor("sync", true, true, false),
                        new CacheRemoteCapabilityDescriptor("async", true, false, true)));

        assertThatThrownBy(validator::afterSingletonsInstantiated).isInstanceOf(CacheConfigurationException.class);
    }

    @Test
    void shouldNotExemptDefaultAsyncModelWhenOnlySyncGatewayIsCustom() {
        // 注解静态绑定到默认异步模型 -> 自定义同步 Gateway 不能豁免异步模型，启动期必须失败
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(QuickCacheGateway.class, NoopCustomSyncGateway::new)
            .withUserConfiguration(AsyncRemoteServiceConfig.class)
            .withPropertyValues("quick.cache.policies.cluster.remote-enabled=true",
                    "quick.cache.policies.cluster.local-enabled=false")
            .run(context -> {
                assertThat(context.getStartupFailure()).isNotNull();
                assertThat(context.getStartupFailure()).isInstanceOf(CacheConfigurationException.class);
            });

        // 无注解绑定异步模型 -> 同步自定义 Gateway 可承载策略，启动通过；程序化调用默认异步模型时运行期入口立即 fail-fast
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.withAop())
            .withBean(QuickCacheGateway.class, NoopCustomSyncGateway::new)
            .withPropertyValues("quick.cache.policies.cluster.remote-enabled=true",
                    "quick.cache.policies.cluster.local-enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                QuickAsyncCacheGateway asyncGateway = context.getBean(QuickAsyncCacheGateway.class);
                assertThatThrownBy(() -> asyncGateway
                    .get(new QuickCacheGetRequest<>(new CacheKey("orders", "1"), "cluster",
                            CacheValueType.of(String.class)))
                    .toCompletableFuture()
                    .get(1, TimeUnit.SECONDS)).hasCauseInstanceOf(CacheConfigurationException.class);
            });
    }

    static class NoopCustomSyncGateway implements QuickCacheGateway {

        @Override
        public <T> Optional<T> get(QuickCacheGetRequest<T> request) {
            return Optional.empty();
        }

        @Override
        public <T> T getOrLoad(QuickCacheLoadRequest<T> request, CacheValueLoader<T> loader) {
            return loader.load();
        }

        @Override
        public <T> void put(QuickCachePutRequest<T> request) {
        }

        @Override
        public void evict(QuickCacheEvictRequest request) {
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class AsyncRemoteServiceConfig {

        @Bean
        AsyncRemoteService asyncRemoteService() {
            return new AsyncRemoteService();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class ReactiveRemoteServiceConfig {

        @Bean
        ReactiveRemoteService reactiveRemoteService() {
            return new ReactiveRemoteService();
        }

    }

    @QuickCacheConfig(cacheName = "async-remote", policy = "cluster")
    static class AsyncRemoteService {

        @QuickCacheable(key = "#id")
        public CompletionStage<String> find(String id) {
            return CompletableFuture.completedFuture(id);
        }

    }

    @QuickCacheConfig(cacheName = "reactive-remote", policy = "cluster")
    static class ReactiveRemoteService {

        @QuickCacheable(key = "#id")
        public Mono<String> find(String id) {
            return Mono.just(id);
        }

    }

    static class InMemoryRemoteStore implements RemoteCacheStore {

        private final Map<String, CacheEntry> entries = new ConcurrentHashMap<>();

        @Override
        public String storeName() {
            return "custom-remote";
        }

        @Override
        public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
            CacheEntry entry = entries.get(storageKey);
            return entry == null ? CacheStoreResult.miss() : CacheStoreResult.hit(entry, Duration.ofMinutes(1));
        }

        @Override
        public void put(String storageKey, CacheEntry entry, Duration ttl) {
            entries.put(storageKey, entry);
        }

        @Override
        public void evict(String storageKey) {
            entries.remove(storageKey);
        }

    }

}
