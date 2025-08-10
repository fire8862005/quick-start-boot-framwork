package org.dw.cache.spi;

public interface CacheVersionStrategy {
    String nextVersion(String namespace, String entity, String id);
}

