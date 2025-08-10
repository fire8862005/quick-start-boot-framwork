package org.dw.cache.core.impl;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.core.CacheClient;
import org.dw.cache.spi.CacheSerializer;
import org.dw.cache.writebehind.LocalWriteBehindQueue;
import org.dw.cache.writebehind.WriteBehindTask;

/**
 * L2 写回装饰器：get 直读，put/evict 入队，异步落后端。
 */
public class WriteBehindCacheClient implements CacheClient {
    private final CacheClient delegate;
    private final LocalWriteBehindQueue queue;
    private final CacheSerializer serializer;

    public WriteBehindCacheClient(CacheClient delegate, LocalWriteBehindQueue queue, CacheSerializer serializer) {
        this.delegate = delegate;
        this.queue = queue;
        this.serializer = serializer;
    }

    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        return delegate.get(key, type);
    }

    @Override
    public <T> void put(String key, T value, Duration ttl) {
        byte[] payload = value instanceof byte[] b ? b : serializer.serialize(value);
        queue.offer(WriteBehindTask.put(key, payload, ttl));
    }

    @Override
    public void evict(String key) {
        queue.offer(WriteBehindTask.evict(key));
    }
}

