package org.dw.cache.store.caffeine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheValueType;
import org.junit.jupiter.api.Test;

class CaffeineCacheStoreTest {

    @Test
    void shouldPutGetAndEvictEntry() {
        CaffeineCacheStore store = new CaffeineCacheStore(100, Duration.ofMinutes(5));
        CacheEntry entry = CacheEntry.of("value");

        store.put("user::1", entry, Duration.ofMinutes(1));

        assertThat(store.get("user::1", CacheValueType.of(String.class)).entry()).isEqualTo(entry);

        store.evict("user::1");

        assertThat(store.get("user::1", CacheValueType.of(String.class)).hit()).isFalse();
    }

}
