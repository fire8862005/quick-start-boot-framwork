package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheInvalidationEvent;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.CacheInvalidationBus;
import org.dw.cache.api.port.CacheInvalidationListener;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.autoconfigure.support.LocalInvalidationSubscriber;
import org.junit.jupiter.api.Test;

class LocalInvalidationSubscriberTest {

    @Test
    void shouldEvictLocalStoreWhenEventComesFromAnotherInstance() {
        RecordingCacheStore localStore = new RecordingCacheStore();
        TestInvalidationBus invalidationBus = new TestInvalidationBus();
        new LocalInvalidationSubscriber("instance-a", invalidationBus, localStore);

        invalidationBus.publish(new CacheInvalidationEvent("instance-b", "user", "user::1"));

        assertThat(localStore.evictedKey).isEqualTo("user::1");
    }

    private static final class TestInvalidationBus implements CacheInvalidationBus {

        private CacheInvalidationListener listener;

        @Override
        public void publish(CacheInvalidationEvent event) {
            if (listener != null) {
                listener.onInvalidate(event);
            }
        }

        @Override
        public void addListener(CacheInvalidationListener listener) {
            this.listener = listener;
        }

    }

    private static final class RecordingCacheStore implements CacheStore {

        private String evictedKey;

        @Override
        public String storeName() {
            return "local";
        }

        @Override
        public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
            return CacheStoreResult.miss();
        }

        @Override
        public void put(String storageKey, CacheEntry entry, Duration ttl) {
        }

        @Override
        public void evict(String storageKey) {
            this.evictedKey = storageKey;
        }

    }

}
