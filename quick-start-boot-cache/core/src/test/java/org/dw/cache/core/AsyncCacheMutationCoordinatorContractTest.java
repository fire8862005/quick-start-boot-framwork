package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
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
import org.dw.cache.api.port.AsyncCacheStore;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheInvalidationListener;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

/**
 * 异步变更观测与失效广播契约测试（对齐同步 CacheWriteCoordinatorContractTest）。
 */
class AsyncCacheMutationCoordinatorContractTest {

    @Test
    void shouldPublishAlignedPutAndEvictEvents() throws Exception {
        RecordingLocalStore local = new RecordingLocalStore();
        RecordingAsyncRemoteStore remote = new RecordingAsyncRemoteStore();
        List<QuickCacheEvent> events = new CopyOnWriteArrayList<>();
        CachePolicyDefinition policy = CachePolicyDefinition.builder("cluster")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(false)
            .build();
        AsyncCacheMutationCoordinator coordinator = new AsyncCacheMutationCoordinator(local, remote, null, failure -> {
        }, events::add, new CacheFailureTranslator(), "node-1");
        CacheKey key = new CacheKey("users", "1");

        coordinator.put(key, "cluster", "alice", policy).toCompletableFuture().get(2, TimeUnit.SECONDS);
        coordinator.evict(key, "cluster", policy).toCompletableFuture().get(2, TimeUnit.SECONDS);

        assertThat(events).extracting(QuickCacheEvent::type)
            .containsExactly(QuickCacheEventType.PUT, QuickCacheEventType.PUT, QuickCacheEventType.EVICT);
        assertThat(events).extracting(QuickCacheEvent::detail).containsExactly("remote-write", "local-write", "evict");
    }

    @Test
    void shouldReportInvalidationFailureWithoutFailingPutOrEvict() {
        RecordingLocalStore local = new RecordingLocalStore();
        RecordingAsyncRemoteStore remote = new RecordingAsyncRemoteStore();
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
        AsyncCacheMutationCoordinator coordinator = new AsyncCacheMutationCoordinator(local, remote, brokenBus,
                failures::add, events::add, new CacheFailureTranslator(), "node-1");
        CacheKey key = new CacheKey("users", "7");

        assertThatCode(
                () -> coordinator.put(key, "cluster", "v1", policy).toCompletableFuture().get(2, TimeUnit.SECONDS))
            .doesNotThrowAnyException();
        assertThat(remote.data.get(key.toStorageKey()).getValue()).isEqualTo("v1");
        assertThat(local.data.get(key.toStorageKey()).getValue()).isEqualTo("v1");
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).stage()).isEqualTo("invalidate");
        assertThat(failures.get(0).recoverable()).isTrue();
        assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.FAILURE && "invalidate".equals(e.detail()));

        assertThatCode(() -> coordinator.evict(key, "cluster", policy).toCompletableFuture().get(2, TimeUnit.SECONDS))
            .doesNotThrowAnyException();
        assertThat(remote.data).doesNotContainKey(key.toStorageKey());
        assertThat(local.data).doesNotContainKey(key.toStorageKey());
        assertThat(failures).hasSize(2);
    }

    @Test
    void shouldContinueWritingLocalStoreWhenObserverThrowsRuntimeException() {
        RecordingLocalStore local = new RecordingLocalStore();
        RecordingAsyncRemoteStore remote = new RecordingAsyncRemoteStore();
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
        AsyncCacheMutationCoordinator coordinator = new AsyncCacheMutationCoordinator(local, remote, brokenBus,
                failure -> {
                    throw new RuntimeException("failure-handler-boom");
                }, event -> {
                    throw new RuntimeException("event-publisher-boom");
                }, new CacheFailureTranslator(), "node-1");
        CacheKey key = new CacheKey("users", "9");

        assertThatCode(
                () -> coordinator.put(key, "cluster", "v9", policy).toCompletableFuture().get(2, TimeUnit.SECONDS))
            .doesNotThrowAnyException();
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
        AsyncCacheMutationCoordinator coordinator = new AsyncCacheMutationCoordinator(local, null, null, failure -> {
        }, event -> {
            throw new AssertionError("fatal-async-observer-error");
        }, new CacheFailureTranslator(), "node-1");

        assertThatThrownBy(() -> coordinator.put(new CacheKey("users", "10"), "default", "v10", policy)
            .toCompletableFuture()
            .get(2, TimeUnit.SECONDS)).hasCauseInstanceOf(AssertionError.class)
            .hasMessageContaining("fatal-async-observer-error");
    }

    @Test
    void shouldReportWriteFailureAndSkipLocalAndInvalidationWhenRemotePutFails() {
        RecordingLocalStore local = new RecordingLocalStore();
        AtomicInteger invalidations = new AtomicInteger();
        List<CacheFailure> failures = new CopyOnWriteArrayList<>();
        List<QuickCacheEvent> events = new CopyOnWriteArrayList<>();
        AsyncCacheStore failingRemote = new AsyncCacheStore() {
            @Override
            public String storeName() {
                return "failing-remote";
            }

            @Override
            public CompletionStage<CacheStoreResult> get(String storageKey, CacheValueType<?> valueType) {
                return CompletableFuture.completedFuture(CacheStoreResult.miss());
            }

            @Override
            public CompletionStage<Void> put(String storageKey, CacheEntry entry, Duration ttl) {
                return CompletableFuture.failedFuture(new IllegalStateException("redis-write-failed"));
            }

            @Override
            public CompletionStage<Void> evict(String storageKey) {
                return CompletableFuture.failedFuture(new IllegalStateException("redis-evict-failed"));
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
        AsyncCacheMutationCoordinator coordinator = new AsyncCacheMutationCoordinator(local, failingRemote, bus,
                failures::add, events::add, new CacheFailureTranslator(), "node-1");
        CacheKey key = new CacheKey("users", "11");

        assertThatThrownBy(
                () -> coordinator.put(key, "cluster", "v11", policy).toCompletableFuture().get(2, TimeUnit.SECONDS))
            .hasCauseInstanceOf(CacheBackendException.class);
        assertThat(local.data).isEmpty();
        assertThat(invalidations).hasValue(0);
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).stage()).isEqualTo("write");
        assertThat(failures.get(0).recoverable()).isFalse();
        assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.FAILURE && "write".equals(e.detail()));
    }

    @Test
    void shouldPublishInvalidationEvenWhenLocalPutOrEvictFailsAfterRemoteCommit() {
        RecordingAsyncRemoteStore remote = new RecordingAsyncRemoteStore();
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
        AsyncCacheMutationCoordinator coordinator = new AsyncCacheMutationCoordinator(failingLocal, remote,
                recordingBus, failures::add, event -> {
                }, new CacheFailureTranslator(), "node-1");
        CacheKey key = new CacheKey("users", "12");

        assertThatThrownBy(
                () -> coordinator.put(key, "cluster", "v12", policy).toCompletableFuture().get(2, TimeUnit.SECONDS))
            .hasCauseInstanceOf(CacheBackendException.class);
        assertThat(remote.data.get(key.toStorageKey()).getValue()).isEqualTo("v12");
        assertThat(invalidations).hasSize(1);
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).stage()).isEqualTo("write");

        assertThatThrownBy(
                () -> coordinator.evict(key, "cluster", policy).toCompletableFuture().get(2, TimeUnit.SECONDS))
            .hasCauseInstanceOf(CacheBackendException.class);
        assertThat(remote.data).doesNotContainKey(key.toStorageKey());
        assertThat(invalidations).hasSize(2);
        assertThat(failures).hasSize(2);
        assertThat(failures.get(1).stage()).isEqualTo("evict");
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

    static class RecordingAsyncRemoteStore implements AsyncCacheStore {

        final Map<String, CacheEntry> data = new ConcurrentHashMap<>();

        @Override
        public String storeName() {
            return "remote";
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

}
