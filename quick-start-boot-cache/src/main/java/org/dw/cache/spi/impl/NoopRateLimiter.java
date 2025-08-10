package org.dw.cache.spi.impl;

import org.dw.cache.spi.CacheRateLimiter;

public class NoopRateLimiter implements CacheRateLimiter {
    @Override
    public boolean allow(String resource) {
        return true;
    }
}

