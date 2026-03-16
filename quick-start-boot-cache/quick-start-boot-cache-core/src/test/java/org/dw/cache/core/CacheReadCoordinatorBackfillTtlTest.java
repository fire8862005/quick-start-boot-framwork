package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.port.CacheFailureHandler;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.QuickCacheEventPublisher;
import org.junit.jupiter.api.Test;

class CacheReadCoordinatorBackfillTtlTest {

    @Test
    void shouldBackfillLocalStoreWithRemoteRemainingTtl() {
        RecordingStore localStore = new RecordingStore();
        CacheStore remoteStore = new CacheStore() {
            @Override
            public String storeName() {
                return "remote";
            }

            @Override
            public Optional<CacheStoreValue> get(String storageKey, Class<?> valueType) {
                return Optional.of(new CacheStoreValue(CacheEntry.of("payload"), Duration.ofSeconds(3)));
            }

            @Override
            public void put(String storageKey, CacheEntry entry, Duration ttl) {
            }

            @Override
            public void evict(String storageKey) {
            }
        };
        CacheReadCoordinator coordinator = new CacheReadCoordinator(localStore, remoteStore, null,
                failure -> {
                }, event -> {
                }, new CacheFailureTranslator());

        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .timeToLive(Duration.ofMinutes(10))
                .build();

        coordinator.read(new QuickCacheGetRequest<>(new org.dw.cache.api.model.CacheKey("user", "1"), "default", String.class), policy);

        assertThat(localStore.lastTtl).isEqualTo(Duration.ofSeconds(3));
    }

    private static final class RecordingStore implements CacheStore {
        private Duration lastTtl;

        @Override
        public String storeName() {
            return "local";
        }

        @Override
        public Optional<CacheStoreValue> get(String storageKey, Class<?> valueType) {
            return Optional.empty();
        }

        @Override
        public void put(String storageKey, CacheEntry entry, Duration ttl) {
            this.lastTtl = ttl;
        }

        @Override
        public void evict(String storageKey) {
        }
    }
}
