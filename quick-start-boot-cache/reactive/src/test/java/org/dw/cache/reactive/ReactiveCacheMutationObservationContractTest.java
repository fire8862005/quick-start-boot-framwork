package org.dw.cache.reactive;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.api.exception.CacheBackendException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheInvalidationListener;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.core.CacheFailureTranslator;
import org.dw.cache.core.CachePolicyResolver;
import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/**
 * 响应式变更观测与失效广播契约测试（对齐同步 CacheWriteCoordinatorContractTest）。
 */
class ReactiveCacheMutationObservationContractTest {

    @Test
    void shouldPublishAlignedPutAndEvictEvents() {
        RecordingLocalStore local = new RecordingLocalStore();
        RecordingReactiveRemoteStore remote = new RecordingReactiveRemoteStore();
        List<QuickCacheEvent> events = new CopyOnWriteArrayList<>();
        CachePolicyDefinition policy = CachePolicyDefinition.builder("cluster")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(false)
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local, remote, null, null,
                new CachePolicyResolver(Map.of("cluster", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "node-1", null, null, failure -> {
                }, events::add, new CacheFailureTranslator());
        CacheKey key = new CacheKey("users", "1");

        StepVerifier.create(gateway.put(new QuickCachePutRequest<>(key, "cluster", "alice"))).verifyComplete();
        StepVerifier.create(gateway.evict(new QuickCacheEvictRequest(key, "cluster"))).verifyComplete();

        assertThat(events).extracting(QuickCacheEvent::type)
            .containsExactly(QuickCacheEventType.PUT, QuickCacheEventType.PUT, QuickCacheEventType.EVICT);
        assertThat(events).extracting(QuickCacheEvent::detail).containsExactly("remote-write", "local-write", "evict");
    }

    @Test
    void shouldReportInvalidationFailureWithoutFailingPutOrEvict() {
        RecordingLocalStore local = new RecordingLocalStore();
        RecordingReactiveRemoteStore remote = new RecordingReactiveRemoteStore();
        List<CacheFailure> failures = new CopyOnWriteArrayList<>();
        List<QuickCacheEvent> events = new CopyOnWriteArrayList<>();
        CacheInvalidationBus brokenBus = new CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                throw new IllegalStateException("pubsub-down");
            }

            @Override
            public void addListener(CacheInvalidationListener listener) {
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("cluster")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(true)
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local, remote, null, brokenBus,
                new CachePolicyResolver(Map.of("cluster", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "node-1", null, null, failures::add, events::add, new CacheFailureTranslator());
        CacheKey key = new CacheKey("users", "7");

        StepVerifier.create(gateway.put(new QuickCachePutRequest<>(key, "cluster", "v1"))).verifyComplete();
        assertThat(remote.data.get(key.toStorageKey()).getValue()).isEqualTo("v1");
        assertThat(local.data.get(key.toStorageKey()).getValue()).isEqualTo("v1");
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).stage()).isEqualTo("invalidate");
        assertThat(failures.get(0).recoverable()).isTrue();
        assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.FAILURE && "invalidate".equals(e.detail()));

        StepVerifier.create(gateway.evict(new QuickCacheEvictRequest(key, "cluster"))).verifyComplete();
        assertThat(remote.data).doesNotContainKey(key.toStorageKey());
        assertThat(local.data).doesNotContainKey(key.toStorageKey());
        assertThat(failures).hasSize(2);
    }

    @Test
    void shouldContinueWritingLocalStoreWhenObserverThrowsRuntimeException() {
        RecordingLocalStore local = new RecordingLocalStore();
        RecordingReactiveRemoteStore remote = new RecordingReactiveRemoteStore();
        CacheInvalidationBus brokenBus = new CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                throw new IllegalStateException("pubsub-down");
            }

            @Override
            public void addListener(CacheInvalidationListener listener) {
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("cluster")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(true)
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local, remote, null, brokenBus,
                new CachePolicyResolver(Map.of("cluster", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "node-1", null, null, failure -> {
                    throw new RuntimeException("failure-handler-boom");
                }, event -> {
                    throw new RuntimeException("event-publisher-boom");
                }, new CacheFailureTranslator());
        CacheKey key = new CacheKey("users", "9");

        StepVerifier.create(gateway.put(new QuickCachePutRequest<>(key, "cluster", "v9"))).verifyComplete();
        assertThat(remote.data.get(key.toStorageKey()).getValue()).isEqualTo("v9");
        assertThat(local.data.get(key.toStorageKey()).getValue()).isEqualTo("v9");
    }

    @Test
    void shouldPropagateErrorFromObserverWithoutSwallowing() {
        RecordingLocalStore local = new RecordingLocalStore();
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local, null, null, null,
                new CachePolicyResolver(Map.of("default", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "node-1", null, null, failure -> {
                }, event -> {
                    throw new AssertionError("fatal-reactive-observer-error");
                }, new CacheFailureTranslator());

        StepVerifier.create(gateway.put(new QuickCachePutRequest<>(new CacheKey("users", "10"), "default", "v10")))
            .expectErrorSatisfies(err -> assertThat(err).isInstanceOf(AssertionError.class)
                .hasMessageContaining("fatal-reactive-observer-error"))
            .verify();
    }

    @Test
    void shouldReportWriteFailureAndSkipLocalAndInvalidationWhenRemotePutFails() {
        RecordingLocalStore local = new RecordingLocalStore();
        AtomicInteger invalidations = new AtomicInteger();
        List<CacheFailure> failures = new CopyOnWriteArrayList<>();
        List<QuickCacheEvent> events = new CopyOnWriteArrayList<>();
        ReactiveCacheStore failingRemote = new ReactiveCacheStore() {
            @Override
            public String storeName() {
                return "failing-remote";
            }

            @Override
            public Mono<CacheStoreResult> get(String storageKey, CacheValueType<?> valueType) {
                return Mono.just(CacheStoreResult.miss());
            }

            @Override
            public Mono<Void> put(String storageKey, CacheEntry entry, Duration ttl) {
                return Mono.error(new IllegalStateException("redis-write-failed"));
            }

            @Override
            public Mono<Void> evict(String storageKey) {
                return Mono.error(new IllegalStateException("redis-evict-failed"));
            }
        };
        CacheInvalidationBus bus = new CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                invalidations.incrementAndGet();
            }

            @Override
            public void addListener(CacheInvalidationListener listener) {
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("cluster")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(true)
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local, failingRemote, null, bus,
                new CachePolicyResolver(Map.of("cluster", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "node-1", null, null, failures::add, events::add, new CacheFailureTranslator());
        CacheKey key = new CacheKey("users", "11");

        StepVerifier.create(gateway.put(new QuickCachePutRequest<>(key, "cluster", "v11")))
            .expectError(CacheBackendException.class)
            .verify();
        assertThat(local.data).isEmpty();
        assertThat(invalidations).hasValue(0);
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).stage()).isEqualTo("write");
        assertThat(failures.get(0).recoverable()).isFalse();
        assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.FAILURE && "write".equals(e.detail()));
    }

    @Test
    void shouldPublishInvalidationEvenWhenLocalPutOrEvictFailsAfterRemoteCommit() {
        RecordingReactiveRemoteStore remote = new RecordingReactiveRemoteStore();
        CacheStore failingLocal = new CacheStore() {
            @Override
            public String storeName() {
                return "failing-local";
            }

            @Override
            public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
                return CacheStoreResult.miss();
            }

            @Override
            public void put(String storageKey, CacheEntry entry, Duration ttl) {
                throw new IllegalStateException("local-put-boom");
            }

            @Override
            public void evict(String storageKey) {
                throw new IllegalStateException("local-evict-boom");
            }
        };
        List<CacheInvalidationEvent> invalidations = new CopyOnWriteArrayList<>();
        List<CacheFailure> failures = new CopyOnWriteArrayList<>();
        CacheInvalidationBus recordingBus = new CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                invalidations.add(event);
            }

            @Override
            public void addListener(CacheInvalidationListener listener) {
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("cluster")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(true)
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(failingLocal, remote, null,
                recordingBus, new CachePolicyResolver(Map.of("cluster", policy)),
                new ReactiveSingleFlight(10, Duration.ofSeconds(1)), "node-1", null, null, failures::add, event -> {
                }, new CacheFailureTranslator());
        CacheKey key = new CacheKey("users", "12");

        StepVerifier.create(gateway.put(new QuickCachePutRequest<>(key, "cluster", "v12")))
            .expectError(CacheBackendException.class)
            .verify();
        assertThat(remote.data.get(key.toStorageKey()).getValue()).isEqualTo("v12");
        assertThat(invalidations).hasSize(1);
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).stage()).isEqualTo("write");

        StepVerifier.create(gateway.evict(new QuickCacheEvictRequest(key, "cluster")))
            .expectError(CacheBackendException.class)
            .verify();
        assertThat(remote.data).doesNotContainKey(key.toStorageKey());
        assertThat(invalidations).hasSize(2);
        assertThat(failures).hasSize(2);
        assertThat(failures.get(1).stage()).isEqualTo("evict");
    }

    @Test
    void shouldOffloadSyncInvalidationBusOffNonBlockingReactorThread() {
        RecordingLocalStore local = new RecordingLocalStore();
        RecordingReactiveRemoteStore remote = new RecordingReactiveRemoteStore();
        java.util.concurrent.atomic.AtomicBoolean ranOnNonBlocking = new java.util.concurrent.atomic.AtomicBoolean(
                true);
        CacheInvalidationBus syncBus = new CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                ranOnNonBlocking.set(Thread.currentThread() instanceof reactor.core.scheduler.NonBlocking);
            }

            @Override
            public void addListener(CacheInvalidationListener listener) {
            }
        };
        CachePolicyDefinition policy = CachePolicyDefinition.builder("cluster")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(true)
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local, remote, null, syncBus,
                new CachePolicyResolver(Map.of("cluster", policy)), new ReactiveSingleFlight(10, Duration.ofSeconds(1)),
                "node-1", null, null, failure -> {
                }, event -> {
                }, new CacheFailureTranslator());

        StepVerifier
            .create(gateway.put(new QuickCachePutRequest<>(new CacheKey("users", "nb-1"), "cluster", "v"))
                .subscribeOn(reactor.core.scheduler.Schedulers.parallel()))
            .verifyComplete();
        assertThat(ranOnNonBlocking.get()).isFalse();
    }

    @Test
    void shouldUseNativeReactiveInvalidationBusAndReportReactivePublishErrors() {
        RecordingLocalStore local = new RecordingLocalStore();
        RecordingReactiveRemoteStore remote = new RecordingReactiveRemoteStore();
        List<CacheFailure> failures = new CopyOnWriteArrayList<>();
        List<QuickCacheEvent> events = new CopyOnWriteArrayList<>();
        AtomicInteger syncBusCalls = new AtomicInteger();
        CacheInvalidationBus syncBus = new CacheInvalidationBus() {
            @Override
            public void publish(CacheInvalidationEvent event) {
                syncBusCalls.incrementAndGet();
            }

            @Override
            public void addListener(CacheInvalidationListener listener) {
            }
        };
        ReactiveCacheInvalidationBus failingReactiveBus = event -> Mono
            .error(new IllegalStateException("reactive-pubsub-down"));
        CachePolicyDefinition policy = CachePolicyDefinition.builder("cluster")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(true)
            .build();
        DefaultQuickReactiveCacheGateway gateway = new DefaultQuickReactiveCacheGateway(local, remote, null, syncBus,
                failingReactiveBus, new CachePolicyResolver(Map.of("cluster", policy)),
                new ReactiveSingleFlight(10, Duration.ofSeconds(1)), "node-1", null, null, failures::add, events::add,
                new CacheFailureTranslator());
        CacheKey key = new CacheKey("users", "r-bus-1");

        StepVerifier.create(gateway.put(new QuickCachePutRequest<>(key, "cluster", "v-react"))).verifyComplete();
        assertThat(syncBusCalls).hasValue(0);
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).stage()).isEqualTo("invalidate");
        assertThat(failures.get(0).recoverable()).isTrue();
        assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.FAILURE && "invalidate".equals(e.detail()));
    }

    static class RecordingLocalStore implements CacheStore {

        final Map<String, CacheEntry> data = new ConcurrentHashMap<>();

        @Override
        public String storeName() {
            return "local";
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

    static class RecordingReactiveRemoteStore implements ReactiveCacheStore {

        final Map<String, CacheEntry> data = new ConcurrentHashMap<>();

        @Override
        public String storeName() {
            return "remote";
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
