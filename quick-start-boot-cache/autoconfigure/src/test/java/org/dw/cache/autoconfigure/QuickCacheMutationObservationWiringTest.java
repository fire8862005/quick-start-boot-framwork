package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.AsyncCacheStore;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheInvalidationListener;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.dw.cache.api.port.RemoteCacheStore;
import org.dw.cache.reactive.QuickReactiveCacheGateway;
import org.dw.cache.reactive.ReactiveCacheStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import reactor.core.publisher.Mono;

/**
 * 验证异步与响应式自动装配路径接入统一安全观测边界（失效广播失败上报、PUT/EVICT 事件与观测 RuntimeException 隔离）。
 */
class QuickCacheMutationObservationWiringTest {

    @Test
    void shouldReportInvalidationFailureAndPublishEventsForAsyncAndReactiveGateways() {
        List<CacheFailure> failures = new CopyOnWriteArrayList<>();
        List<QuickCacheEvent> events = new CopyOnWriteArrayList<>();
        InMemoryAsyncRemoteStore asyncRemote = new InMemoryAsyncRemoteStore();
        InMemoryReactiveRemoteStore reactiveRemote = new InMemoryReactiveRemoteStore();
        CacheInvalidationBus brokenBus = new CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                throw new IllegalStateException("pubsub-down");
            }

            @Override
            public void addListener(CacheInvalidationListener listener) {
            }
        };

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.all())
            .withBean(AsyncCacheStore.class, () -> asyncRemote)
            .withBean(ReactiveCacheStore.class, () -> reactiveRemote)
            .withBean(CacheInvalidationBus.class, () -> brokenBus)
            .withBean(CacheFailureHandler.class, () -> failures::add)
            .withBean(QuickCacheEventPublisher.class, () -> events::add)
            .withPropertyValues("quick.cache.policies.cluster.local-enabled=true",
                    "quick.cache.policies.cluster.remote-enabled=true",
                    "quick.cache.policies.cluster.invalidation-enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();

                QuickAsyncCacheGateway asyncGateway = context.getBean(QuickAsyncCacheGateway.class);
                CacheKey asyncKey = new CacheKey("orders", "async-1");
                assertThatCode(() -> asyncGateway.put(new QuickCachePutRequest<>(asyncKey, "cluster", "v-async"))
                    .toCompletableFuture()
                    .get(2, TimeUnit.SECONDS)).doesNotThrowAnyException();
                assertThat(asyncRemote.data).containsKey(asyncKey.toStorageKey());
                assertThat(failures)
                    .anyMatch(f -> "invalidate".equals(f.stage()) && asyncKey.equals(f.cacheKey()) && f.recoverable());
                assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.PUT
                        && "remote-write".equals(e.detail()) && asyncKey.equals(e.cacheKey()));
                assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.PUT && "local-write".equals(e.detail())
                        && asyncKey.equals(e.cacheKey()));
                assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.FAILURE
                        && "invalidate".equals(e.detail()) && asyncKey.equals(e.cacheKey()));

                assertThatCode(() -> asyncGateway.evict(new QuickCacheEvictRequest(asyncKey, "cluster"))
                    .toCompletableFuture()
                    .get(2, TimeUnit.SECONDS)).doesNotThrowAnyException();
                assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.EVICT && "evict".equals(e.detail())
                        && asyncKey.equals(e.cacheKey()));

                QuickReactiveCacheGateway reactiveGateway = context.getBean(QuickReactiveCacheGateway.class);
                CacheKey reactiveKey = new CacheKey("orders", "reactive-1");
                assertThatCode(() -> reactiveGateway.put(new QuickCachePutRequest<>(reactiveKey, "cluster", "v-react"))
                    .block(Duration.ofSeconds(2))).doesNotThrowAnyException();
                assertThat(reactiveRemote.data).containsKey(reactiveKey.toStorageKey());
                assertThat(failures).anyMatch(
                        f -> "invalidate".equals(f.stage()) && reactiveKey.equals(f.cacheKey()) && f.recoverable());
                assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.PUT
                        && "remote-write".equals(e.detail()) && reactiveKey.equals(e.cacheKey()));
                assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.PUT && "local-write".equals(e.detail())
                        && reactiveKey.equals(e.cacheKey()));
                assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.FAILURE
                        && "invalidate".equals(e.detail()) && reactiveKey.equals(e.cacheKey()));

                assertThatCode(() -> reactiveGateway.evict(new QuickCacheEvictRequest(reactiveKey, "cluster"))
                    .block(Duration.ofSeconds(2))).doesNotThrowAnyException();
                assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.EVICT && "evict".equals(e.detail())
                        && reactiveKey.equals(e.cacheKey()));
            });
    }

    @Test
    void shouldIsolateObserverRuntimeExceptionInAsyncAndReactiveGateways() {
        InMemoryAsyncRemoteStore asyncRemote = new InMemoryAsyncRemoteStore();
        InMemoryReactiveRemoteStore reactiveRemote = new InMemoryReactiveRemoteStore();
        CacheInvalidationBus brokenBus = new CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                throw new IllegalStateException("pubsub-down");
            }

            @Override
            public void addListener(CacheInvalidationListener listener) {
            }
        };

        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.all())
            .withBean(AsyncCacheStore.class, () -> asyncRemote)
            .withBean(ReactiveCacheStore.class, () -> reactiveRemote)
            .withBean(CacheInvalidationBus.class, () -> brokenBus)
            .withBean(CacheFailureHandler.class, () -> failure -> {
                throw new RuntimeException("failure-handler-boom");
            })
            .withBean(QuickCacheEventPublisher.class, () -> event -> {
                throw new RuntimeException("event-publisher-boom");
            })
            .withPropertyValues("quick.cache.policies.cluster.local-enabled=true",
                    "quick.cache.policies.cluster.remote-enabled=true",
                    "quick.cache.policies.cluster.invalidation-enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();

                QuickAsyncCacheGateway asyncGateway = context.getBean(QuickAsyncCacheGateway.class);
                CacheKey asyncKey = new CacheKey("orders", "async-obs");
                assertThatCode(() -> asyncGateway.put(new QuickCachePutRequest<>(asyncKey, "cluster", "v1"))
                    .toCompletableFuture()
                    .get(2, TimeUnit.SECONDS)).doesNotThrowAnyException();
                assertThat(asyncRemote.data).containsKey(asyncKey.toStorageKey());

                QuickReactiveCacheGateway reactiveGateway = context.getBean(QuickReactiveCacheGateway.class);
                CacheKey reactiveKey = new CacheKey("orders", "reactive-obs");
                assertThatCode(() -> reactiveGateway.put(new QuickCachePutRequest<>(reactiveKey, "cluster", "v2"))
                    .block(Duration.ofSeconds(2))).doesNotThrowAnyException();
                assertThat(reactiveRemote.data).containsKey(reactiveKey.toStorageKey());
            });
    }

    @Test
    void shouldIncrementQuickCacheEventMetricsViaDefaultSpringEventPipelineAndReportEvictFailuresAcrossAllModels() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        List<CacheFailure> failures = new CopyOnWriteArrayList<>();
        InMemorySyncRemoteStore syncRemote = new InMemorySyncRemoteStore();
        InMemoryAsyncRemoteStore asyncRemote = new InMemoryAsyncRemoteStore();
        InMemoryReactiveRemoteStore reactiveRemote = new InMemoryReactiveRemoteStore();
        CacheInvalidationBus brokenBus = new CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                throw new IllegalStateException("pubsub-down");
            }

            @Override
            public void addListener(CacheInvalidationListener listener) {
            }
        };

        // 不覆盖 QuickCacheEventPublisher，验证默认 SpringQuickCacheEventPublisher ->
        // ApplicationEventPublisher -> QuickCacheMetricsListener 链路
        new ApplicationContextRunner().withConfiguration(QuickCacheTestAutoConfigurations.all())
            .withBean(MeterRegistry.class, () -> meterRegistry)
            .withBean(RemoteCacheStore.class, () -> syncRemote)
            .withBean(AsyncCacheStore.class, () -> asyncRemote)
            .withBean(ReactiveCacheStore.class, () -> reactiveRemote)
            .withBean(CacheInvalidationBus.class, () -> brokenBus)
            .withBean(CacheFailureHandler.class, () -> failures::add)
            .withPropertyValues("quick.cache.policies.cluster.local-enabled=true",
                    "quick.cache.policies.cluster.remote-enabled=true",
                    "quick.cache.policies.cluster.invalidation-enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();

                QuickCacheGateway syncGateway = context.getBean(QuickCacheGateway.class);
                QuickAsyncCacheGateway asyncGateway = context.getBean(QuickAsyncCacheGateway.class);
                QuickReactiveCacheGateway reactiveGateway = context.getBean(QuickReactiveCacheGateway.class);

                CacheKey syncKey = new CacheKey("orders", "sync-m1");
                CacheKey asyncKey = new CacheKey("orders", "async-m1");
                CacheKey reactiveKey = new CacheKey("orders", "reactive-m1");

                syncGateway.put(new QuickCachePutRequest<>(syncKey, "cluster", "v1"));
                syncGateway.evict(new QuickCacheEvictRequest(syncKey, "cluster"));

                asyncGateway.put(new QuickCachePutRequest<>(asyncKey, "cluster", "v2"))
                    .toCompletableFuture()
                    .get(2, TimeUnit.SECONDS);
                asyncGateway.evict(new QuickCacheEvictRequest(asyncKey, "cluster"))
                    .toCompletableFuture()
                    .get(2, TimeUnit.SECONDS);

                reactiveGateway.put(new QuickCachePutRequest<>(reactiveKey, "cluster", "v3"))
                    .block(Duration.ofSeconds(2));
                reactiveGateway.evict(new QuickCacheEvictRequest(reactiveKey, "cluster")).block(Duration.ofSeconds(2));

                // 三条模型 EVICT 广播失败均上报 EVICT + invalidate + recoverable=true
                assertThat(failures)
                    .filteredOn(f -> f.operationType() == QuickCacheOperationType.EVICT
                            && "invalidate".equals(f.stage()) && f.recoverable())
                    .extracting(CacheFailure::cacheKey)
                    .containsExactlyInAnyOrder(syncKey, asyncKey, reactiveKey);

                // 默认 Spring 事件管道驱动 Micrometer quick.cache.events 指标（含 stage 标签）
                assertThat(meterRegistry.find("quick.cache.events")
                    .tag("type", "put")
                    .tag("cache", "orders")
                    .tag("store", "sync-remote")
                    .tag("stage", "remote-write")
                    .counter()
                    .count()).isEqualTo(1.0);
                assertThat(meterRegistry.find("quick.cache.events")
                    .tag("type", "put")
                    .tag("cache", "orders")
                    .tag("store", "async-remote")
                    .tag("stage", "remote-write")
                    .counter()
                    .count()).isEqualTo(1.0);
                assertThat(meterRegistry.find("quick.cache.events")
                    .tag("type", "put")
                    .tag("cache", "orders")
                    .tag("store", "reactive-remote")
                    .tag("stage", "remote-write")
                    .counter()
                    .count()).isEqualTo(1.0);
                assertThat(meterRegistry.find("quick.cache.events")
                    .tag("type", "evict")
                    .tag("cache", "orders")
                    .tag("store", "none")
                    .tag("stage", "evict")
                    .counter()
                    .count()).isEqualTo(3.0);
                assertThat(meterRegistry.find("quick.cache.events")
                    .tag("type", "failure")
                    .tag("cache", "orders")
                    .tag("store", "none")
                    .tag("stage", "invalidate")
                    .counter()
                    .count()).isEqualTo(6.0);
            });
    }

    static class InMemorySyncRemoteStore implements RemoteCacheStore {

        final Map<String, CacheEntry> data = new ConcurrentHashMap<>();

        @Override
        public String storeName() {
            return "sync-remote";
        }

        @Override
        public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
            CacheEntry entry = data.get(storageKey);
            return entry == null ? CacheStoreResult.miss() : CacheStoreResult.hit(entry, Duration.ofMinutes(1));
        }

        @Override
        public void put(String storageKey, CacheEntry entry, Duration ttl) {
            data.put(storageKey, entry);
        }

        @Override
        public void evict(String storageKey) {
            data.remove(storageKey);
        }

    }

    static class InMemoryAsyncRemoteStore implements AsyncCacheStore {

        final Map<String, CacheEntry> data = new ConcurrentHashMap<>();

        @Override
        public String storeName() {
            return "async-remote";
        }

        @Override
        public CompletionStage<CacheStoreResult> get(String storageKey, CacheValueType<?> valueType) {
            CacheEntry entry = data.get(storageKey);
            return CompletableFuture.completedFuture(
                    entry == null ? CacheStoreResult.miss() : CacheStoreResult.hit(entry, Duration.ofMinutes(1)));
        }

        @Override
        public CompletionStage<Void> put(String storageKey, CacheEntry entry, Duration ttl) {
            data.put(storageKey, entry);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<Void> evict(String storageKey) {
            data.remove(storageKey);
            return CompletableFuture.completedFuture(null);
        }

    }

    static class InMemoryReactiveRemoteStore implements ReactiveCacheStore {

        final Map<String, CacheEntry> data = new ConcurrentHashMap<>();

        @Override
        public String storeName() {
            return "reactive-remote";
        }

        @Override
        public Mono<CacheStoreResult> get(String storageKey, CacheValueType<?> valueType) {
            CacheEntry entry = data.get(storageKey);
            return Mono
                .just(entry == null ? CacheStoreResult.miss() : CacheStoreResult.hit(entry, Duration.ofMinutes(1)));
        }

        @Override
        public Mono<Void> put(String storageKey, CacheEntry entry, Duration ttl) {
            return Mono.fromRunnable(() -> data.put(storageKey, entry));
        }

        @Override
        public Mono<Void> evict(String storageKey) {
            return Mono.fromRunnable(() -> data.remove(storageKey));
        }

    }

}
