package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheFailure;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheInvalidationListener;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

/**
 * B4 回归测试：本地空值 TTL、事件 stage 对齐、广播失败契约与观测回调异常隔离（RuntimeException 隔离、Error 透传）。
 */
class CacheWriteCoordinatorContractTest {

    @Test
    void shouldUseNullValueTtlWhenWritingNullToLocalStore() {
        RecordingStore local = new RecordingStore("local");
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .timeToLive(Duration.ofMinutes(10))
            .nullValueTimeToLive(Duration.ofSeconds(15))
            .cacheNullValues(true)
            .localEnabled(true)
            .remoteEnabled(false)
            .build();
        CacheWriteCoordinator coordinator = new CacheWriteCoordinator(local, null, null, failure -> {
        }, event -> {
        }, new CacheFailureTranslator(), "node-1");

        coordinator.put(new CacheKey("users", "404"), "default", null, policy);

        assertThat(local.lastTtl.get()).isEqualTo(Duration.ofSeconds(15));
    }

    @Test
    void shouldPublishAlignedWriteEventStages() {
        RecordingStore local = new RecordingStore("local");
        RecordingStore remote = new RecordingStore("remote");
        List<QuickCacheEvent> events = new ArrayList<>();
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(false)
            .build();
        CacheWriteCoordinator coordinator = new CacheWriteCoordinator(local, remote, null, failure -> {
        }, events::add, new CacheFailureTranslator(), "node-1");

        coordinator.put(new CacheKey("users", "1"), "default", "alice", policy);

        assertThat(events).extracting(QuickCacheEvent::detail).containsExactly("remote-write", "local-write");
    }

    @Test
    void shouldKeepWrittenValuesAndSucceedWhenInvalidationPublishFailsOnPutAndEvict() {
        RecordingStore local = new RecordingStore("local");
        RecordingStore remote = new RecordingStore("remote");
        List<CacheFailure> failures = new ArrayList<>();
        List<QuickCacheEvent> events = new ArrayList<>();
        CacheInvalidationBus brokenBus = new CacheInvalidationBus() {
            @Override
            public void publish(org.dw.cache.api.model.CacheInvalidationEvent event) {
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
        CacheWriteCoordinator coordinator = new CacheWriteCoordinator(local, remote, brokenBus, failures::add,
                events::add, new CacheFailureTranslator(), "node-1");
        CacheKey key = new CacheKey("users", "7");

        assertThatCode(() -> coordinator.put(key, "cluster", "v1", policy)).doesNotThrowAnyException();
        assertThat(remote.data.get(key.toStorageKey()).getValue()).isEqualTo("v1");
        assertThat(local.data.get(key.toStorageKey()).getValue()).isEqualTo("v1");
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).stage()).isEqualTo("invalidate");
        assertThat(events).anyMatch(e -> e.type() == QuickCacheEventType.FAILURE && "invalidate".equals(e.detail()));

        assertThatCode(() -> coordinator.evict(key, "cluster", policy)).doesNotThrowAnyException();
        assertThat(remote.data).doesNotContainKey(key.toStorageKey());
        assertThat(local.data).doesNotContainKey(key.toStorageKey());
        assertThat(failures).hasSize(2);
    }

    @Test
    void shouldContinueWritingLocalStoreWhenRemotePutEventListenerThrowsRuntimeException() {
        RecordingStore local = new RecordingStore("local");
        RecordingStore remote = new RecordingStore("remote");
        CachePolicyDefinition policy = CachePolicyDefinition.builder("cluster")
            .localEnabled(true)
            .remoteEnabled(true)
            .invalidationEnabled(false)
            .build();
        CacheWriteCoordinator coordinator = new CacheWriteCoordinator(local, remote, null, failure -> {
            throw new RuntimeException("failure-handler-boom");
        }, event -> {
            throw new RuntimeException("event-listener-boom");
        }, new CacheFailureTranslator(), "node-1");
        CacheKey key = new CacheKey("users", "9");

        assertThatCode(() -> coordinator.put(key, "cluster", "v9", policy)).doesNotThrowAnyException();
        assertThat(remote.data.get(key.toStorageKey()).getValue()).isEqualTo("v9");
        assertThat(local.data.get(key.toStorageKey()).getValue()).isEqualTo("v9");
    }

    @Test
    void shouldPropagateErrorFromObserverWithoutSwallowing() {
        RecordingStore local = new RecordingStore("local");
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
            .localEnabled(true)
            .remoteEnabled(false)
            .build();
        CacheWriteCoordinator coordinator = new CacheWriteCoordinator(local, null, null, failure -> {
        }, event -> {
            throw new AssertionError("fatal-observer-error");
        }, new CacheFailureTranslator(), "node-1");

        assertThatThrownBy(() -> coordinator.put(new CacheKey("users", "10"), "default", "v10", policy))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("fatal-observer-error");
    }

    @Test
    void shouldPublishInvalidationEvenWhenLocalPutOrEvictFailsAfterRemoteCommit() {
        RecordingStore remote = new RecordingStore("remote");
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
        List<org.dw.cache.api.model.CacheInvalidationEvent> invalidations = new ArrayList<>();
        List<CacheFailure> failures = new ArrayList<>();
        CacheInvalidationBus recordingBus = new CacheInvalidationBus() {
            @Override
            public void publish(org.dw.cache.api.model.CacheInvalidationEvent event) {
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
        CacheWriteCoordinator coordinator = new CacheWriteCoordinator(failingLocal, remote, recordingBus, failures::add,
                event -> {
                }, new CacheFailureTranslator(), "node-1");
        CacheKey key = new CacheKey("users", "12");

        assertThatThrownBy(() -> coordinator.put(key, "cluster", "v12", policy))
            .isInstanceOf(org.dw.cache.api.exception.CacheBackendException.class);
        assertThat(remote.data.get(key.toStorageKey()).getValue()).isEqualTo("v12");
        assertThat(invalidations).hasSize(1);
        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).stage()).isEqualTo("write");

        assertThatThrownBy(() -> coordinator.evict(key, "cluster", policy))
            .isInstanceOf(org.dw.cache.api.exception.CacheBackendException.class);
        assertThat(remote.data).doesNotContainKey(key.toStorageKey());
        assertThat(invalidations).hasSize(2);
        assertThat(failures).hasSize(2);
        assertThat(failures.get(1).stage()).isEqualTo("evict");
    }

    static class RecordingStore implements CacheStore {

        private final String name;

        final Map<String, CacheEntry> data = new ConcurrentHashMap<>();

        final AtomicReference<Duration> lastTtl = new AtomicReference<>();

        RecordingStore(String name) {
            this.name = name;
        }

        @Override
        public String storeName() {
            return name;
        }

        @Override
        public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
            CacheEntry entry = data.get(storageKey);
            return entry == null ? CacheStoreResult.miss() : CacheStoreResult.hit(entry, Duration.ofMinutes(1));
        }

        @Override
        public void put(String storageKey, CacheEntry entry, Duration ttl) {
            data.put(storageKey, entry);
            lastTtl.set(ttl);
        }

        @Override
        public void evict(String storageKey) {
            data.remove(storageKey);
        }

    }

}
