package org.dw.cache.core.impl;

import java.time.Duration;
import java.util.Optional;

import org.dw.cache.core.CacheClient;

public class NoopCacheClient implements CacheClient {
    @Override
    public <T> Optional<T> get(String key, Class<T> type) {
        return Optional.empty();
    }

    @Override
    public <T> void put(String key, T value, Duration ttl) {
        // no-op
    }

    @Override
    public void evict(String key) {
        // no-op
    }
}

