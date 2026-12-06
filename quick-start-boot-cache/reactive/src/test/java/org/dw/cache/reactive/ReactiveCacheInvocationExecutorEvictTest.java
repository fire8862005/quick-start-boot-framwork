package org.dw.cache.reactive;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheOperationType;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.core.CacheInvocationContext;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.SpelValueEvaluator;
import org.dw.cache.core.support.NoopCacheInvalidationBus;
import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

/**
 * B3 回归测试：Reactive @QuickCacheEvict 兼容 Mono<Void>、非空 Mono<T>、上游错误与取消路径。
 */
class ReactiveCacheInvocationExecutorEvictTest {

    @Test
    void shouldEvictExactlyOnceOnMonoVoidCompletion() throws Exception {
        RecordingStore store = new RecordingStore();
        ReactiveCacheInvocationExecutor executor = createExecutor(store);
        Method method = SampleTarget.class.getMethod("deleteVoid", String.class);
        String storageKey = new CacheKey("items", "1").toStorageKey();
        store.put(storageKey, CacheEntry.of("v1"), Duration.ofMinutes(1));
        AtomicInteger invocations = new AtomicInteger();

        Mono<?> mono = (Mono<?>) executor.invoke(new CacheInvocationContext(QuickCacheOperationType.EVICT, method,
                new Object[] { "1" }, () -> Mono.fromRunnable(invocations::incrementAndGet), () -> Mono.empty()));

        StepVerifier.create(mono).verifyComplete();
        assertThat(invocations).hasValue(1);
        assertThat(store.evictCount(storageKey)).isEqualTo(1);
        assertThat(store.get(storageKey, CacheValueType.of(String.class)).hit()).isFalse();
    }

    @Test
    void shouldEvictExactlyOnceAndPreserveValueOnNonEmptyMono() throws Exception {
        RecordingStore store = new RecordingStore();
        ReactiveCacheInvocationExecutor executor = createExecutor(store);
        Method method = SampleTarget.class.getMethod("deleteReturning", String.class);
        String storageKey = new CacheKey("items", "2").toStorageKey();
        store.put(storageKey, CacheEntry.of("v2"), Duration.ofMinutes(1));
        AtomicInteger invocations = new AtomicInteger();

        @SuppressWarnings("unchecked")
        Mono<String> mono = (Mono<String>) executor.invoke(new CacheInvocationContext(QuickCacheOperationType.EVICT,
                method, new Object[] { "2" }, () -> Mono.fromSupplier(() -> {
                    invocations.incrementAndGet();
                    return "deleted-2";
                }), () -> Mono.empty()));

        StepVerifier.create(mono).expectNext("deleted-2").verifyComplete();
        assertThat(invocations).hasValue(1);
        assertThat(store.evictCount(storageKey)).isEqualTo(1);
    }

    @Test
    void shouldNotEvictWhenSourceErrors() throws Exception {
        RecordingStore store = new RecordingStore();
        ReactiveCacheInvocationExecutor executor = createExecutor(store);
        Method method = SampleTarget.class.getMethod("deleteVoid", String.class);
        String storageKey = new CacheKey("items", "3").toStorageKey();
        store.put(storageKey, CacheEntry.of("v3"), Duration.ofMinutes(1));

        Mono<?> mono = (Mono<?>) executor.invoke(new CacheInvocationContext(QuickCacheOperationType.EVICT, method,
                new Object[] { "3" }, () -> Mono.error(new IllegalStateException("db-failed")), () -> Mono.empty()));

        StepVerifier.create(mono).expectErrorMessage("db-failed").verify();
        assertThat(store.evictCount(storageKey)).isZero();
        assertThat(store.get(storageKey, CacheValueType.of(String.class)).hit()).isTrue();
    }

    @Test
    void shouldNotEvictWhenDownstreamCancels() throws Exception {
        RecordingStore store = new RecordingStore();
        ReactiveCacheInvocationExecutor executor = createExecutor(store);
        Method method = SampleTarget.class.getMethod("deleteVoid", String.class);
        String storageKey = new CacheKey("items", "4").toStorageKey();
        store.put(storageKey, CacheEntry.of("v4"), Duration.ofMinutes(1));
        Sinks.One<Void> sink = Sinks.one();

        Mono<?> mono = (Mono<?>) executor.invoke(new CacheInvocationContext(QuickCacheOperationType.EVICT, method,
                new Object[] { "4" }, sink::asMono, () -> Mono.empty()));

        StepVerifier.create(mono).thenCancel().verify();
        assertThat(store.evictCount(storageKey)).isZero();
        assertThat(store.get(storageKey, CacheValueType.of(String.class)).hit()).isTrue();
    }

    private ReactiveCacheInvocationExecutor createExecutor(RecordingStore store) {
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(store,
                new NoopReactiveCacheStore(), new NoopReactiveCacheLeaseService(), new NoopCacheInvalidationBus(),
                new CachePolicyResolver(Map.of("default", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "test");
        return new ReactiveCacheInvocationExecutor(gateway, new CacheMetadataResolver(), new SpelValueEvaluator());
    }

    @QuickCacheConfig(cacheName = "items")
    static class SampleTarget {

        @QuickCacheEvict(key = "#id")
        public Mono<Void> deleteVoid(String id) {
            return Mono.empty();
        }

        @QuickCacheEvict(key = "#id")
        public Mono<String> deleteReturning(String id) {
            return Mono.just("deleted-" + id);
        }

    }

    static class RecordingStore implements CacheStore {

        private final Map<String, CacheEntry> data = new ConcurrentHashMap<>();

        private final Map<String, AtomicInteger> evicts = new ConcurrentHashMap<>();

        @Override
        public String storeName() {
            return "recording-local";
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
            evicts.computeIfAbsent(storageKey, ignored -> new AtomicInteger()).incrementAndGet();
            data.remove(storageKey);
        }

        int evictCount(String storageKey) {
            AtomicInteger counter = evicts.get(storageKey);
            return counter == null ? 0 : counter.get();
        }

    }

}
