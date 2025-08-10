package org.dw.cache.spi.impl;

import org.dw.cache.spi.CacheVersionStrategy;

public class TimestampVersionStrategy implements CacheVersionStrategy {
    @Override
    public String nextVersion(String namespace, String entity, String id) {
        return String.valueOf(System.currentTimeMillis());
    }
}

