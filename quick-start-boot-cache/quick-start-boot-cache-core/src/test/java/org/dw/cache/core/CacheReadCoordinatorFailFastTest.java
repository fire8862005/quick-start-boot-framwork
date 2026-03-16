package org.dw.cache.core;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;

import org.dw.cache.api.exception.CacheSerializationException;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CachePolicyDefinition;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.port.CacheStore;
import org.junit.jupiter.api.Test;

class CacheReadCoordinatorFailFastTest {

    @Test
    void shouldThrowWhenCachedValueTypeIsInvalid() {
        CacheStore remoteStore = new CacheStore() {
            @Override
            public String storeName() {
                return "remote";
            }

            @Override
            public Optional<CacheStoreValue> get(String storageKey, Class<?> valueType) {
                return Optional.of(new CacheStoreValue(CacheEntry.of(123L), null));
            }

            @Override
            public void put(String storageKey, CacheEntry entry, java.time.Duration ttl) {
            }

            @Override
            public void evict(String storageKey) {
            }
        };
        CacheReadCoordinator coordinator = new CacheReadCoordinator(null, remoteStore, null,
                failure -> {
                }, event -> {
                }, new CacheFailureTranslator());

        assertThatThrownBy(() -> coordinator.read(
                new QuickCacheGetRequest<>(new org.dw.cache.api.model.CacheKey("user", "1"), "default", String.class),
                CachePolicyDefinition.builder("default").remoteEnabled(true).build()))
                .isInstanceOf(CacheSerializationException.class);
    }
}
