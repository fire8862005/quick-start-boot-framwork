package org.dw.cache.spi;

public interface CacheRateLimiter {
    boolean allow(String resource);
}

