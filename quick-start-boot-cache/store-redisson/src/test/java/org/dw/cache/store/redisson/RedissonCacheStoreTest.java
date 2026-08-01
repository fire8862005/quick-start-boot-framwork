package org.dw.cache.store.redisson;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.CacheCodec;
import org.junit.jupiter.api.Test;
import org.redisson.api.RBucket;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.Codec;
import org.redisson.client.codec.ByteArrayCodec;

class RedissonCacheStoreTest {

    @Test
    void shouldDecodeBucketValue() {
        RedissonClient redissonClient = mock(RedissonClient.class);
        @SuppressWarnings("unchecked")
        RBucket<byte[]> bucket = mock(RBucket.class);
        RScript script = mock(RScript.class);
        CacheCodec cacheCodec = mock(CacheCodec.class);
        CacheEntry entry = CacheEntry.of("payload");
        when(redissonClient.<byte[]>getBucket("user::1", ByteArrayCodec.INSTANCE)).thenReturn(bucket);
        when(redissonClient.getScript(org.mockito.ArgumentMatchers.any(Codec.class))).thenReturn(script);
        when(script.eval(org.mockito.ArgumentMatchers.eq(RScript.Mode.READ_ONLY), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.eq(RScript.ReturnType.MULTI),
                org.mockito.ArgumentMatchers.eq(java.util.List.of("user::1"))))
            .thenReturn(java.util.List.of(new byte[] { 1, 2, 3 }, 5_000L));
        when(cacheCodec.decode(org.mockito.ArgumentMatchers.eq(new byte[] { 1, 2, 3 }),
                org.mockito.ArgumentMatchers.any()))
            .thenReturn(entry);

        RedissonCacheStore store = new RedissonCacheStore(redissonClient, cacheCodec);

        assertThat(store.get("user::1", CacheValueType.of(String.class)).entry()).isEqualTo(entry);
    }

    @Test
    void shouldWriteEncodedValueToBucket() {
        RedissonClient redissonClient = mock(RedissonClient.class);
        @SuppressWarnings("unchecked")
        RBucket<byte[]> bucket = mock(RBucket.class);
        CacheCodec cacheCodec = mock(CacheCodec.class);
        CacheEntry entry = CacheEntry.of("payload");
        when(redissonClient.<byte[]>getBucket("user::1", ByteArrayCodec.INSTANCE)).thenReturn(bucket);
        when(cacheCodec.encode(entry)).thenReturn(new byte[] { 9 });

        RedissonCacheStore store = new RedissonCacheStore(redissonClient, cacheCodec);
        store.put("user::1", entry, Duration.ofSeconds(5));

        verify(bucket).set(new byte[] { 9 }, Duration.ofSeconds(5));
        verify(redissonClient).getBucket("user::1", ByteArrayCodec.INSTANCE);
    }

}
