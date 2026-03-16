package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

class CacheWriteCoordinatorNullPolicyTest {

    @Test
    void shouldEvictInsteadOfCachingNullWhenPolicyDisablesNullCaching() {
        RecordingStore localStore = new RecordingStore();
        RecordingStore remoteStore = new RecordingStore();
        CacheWriteCoordinator coordinator = new CacheWriteCoordinator(localStore, remoteStore, null,
                failure -> {
                }, event -> {
                }, new CacheFailureTranslator(), "instance");
        CachePolicyDefinition policy = CachePolicyDefinition.builder("default")
                .cacheNullValues(false)
                .build();

        coordinator.put(new org.dw.cache.api.model.CacheKey("user", "1"), "default", null, policy);

        assertThat(localStore.putCount).isZero();
        assertThat(remoteStore.putCount).isZero();
        assertThat(localStore.evictCount).isEqualTo(1);
        assertThat(remoteStore.evictCount).isEqualTo(1);
    }

    private static final class RecordingStore implements CacheStore {
        private int putCount;
        private int evictCount;

        @Override
        public String storeName() {
            return "recording";
        }

        @Override
        public Optional<CacheStoreValue> get(String storageKey, Class<?> valueType) {
            return Optional.empty();
        }

        @Override
        public void put(String storageKey, CacheEntry entry, Duration ttl) {
            putCount++;
        }

        @Override
        public void evict(String storageKey) {
            evictCount++;
        }
    }
}
