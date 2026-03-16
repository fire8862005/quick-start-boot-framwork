package org.dw.cache.store.redisson;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreValue;
import org.dw.cache.api.port.CacheCodec;
import org.junit.jupiter.api.Test;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;

class RedissonCacheStoreTest {

    @Test
    void shouldDecodeBucketValue() {
        RedissonClient redissonClient = mock(RedissonClient.class);
        @SuppressWarnings("unchecked")
        RBucket<byte[]> bucket = mock(RBucket.class);
        CacheCodec cacheCodec = mock(CacheCodec.class);
        CacheEntry entry = CacheEntry.of("payload");
        when(redissonClient.<byte[]>getBucket("user::1")).thenReturn(bucket);
        when(bucket.get()).thenReturn(new byte[]{1, 2, 3});
        when(cacheCodec.decode(new byte[]{1, 2, 3}, String.class)).thenReturn(entry);

        RedissonCacheStore store = new RedissonCacheStore(redissonClient, cacheCodec);

        assertThat(store.get("user::1", String.class)).map(CacheStoreValue::entry).contains(entry);
    }

    @Test
    void shouldWriteEncodedValueToBucket() {
        RedissonClient redissonClient = mock(RedissonClient.class);
        @SuppressWarnings("unchecked")
        RBucket<byte[]> bucket = mock(RBucket.class);
        CacheCodec cacheCodec = mock(CacheCodec.class);
        CacheEntry entry = CacheEntry.of("payload");
        when(redissonClient.<byte[]>getBucket("user::1")).thenReturn(bucket);
        when(cacheCodec.encode(entry)).thenReturn(new byte[]{9});

        RedissonCacheStore store = new RedissonCacheStore(redissonClient, cacheCodec);
        store.put("user::1", entry, Duration.ofSeconds(5));

        verify(bucket).set(new byte[]{9}, Duration.ofSeconds(5));
    }
}
