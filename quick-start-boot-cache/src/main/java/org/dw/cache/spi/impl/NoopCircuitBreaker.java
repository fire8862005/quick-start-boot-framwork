package org.dw.cache.spi.impl;

import java.util.concurrent.TimeUnit;

import org.dw.cache.spi.CacheCircuitBreaker;

public class NoopCircuitBreaker implements CacheCircuitBreaker {
    @Override
    public boolean allow(String resource) {
        return true;
    }

    @Override
    public void onSuccess(String resource, long duration, TimeUnit unit) {
    }

    @Override
    public void onError(String resource, long duration, TimeUnit unit, Throwable t) {
    }
}

