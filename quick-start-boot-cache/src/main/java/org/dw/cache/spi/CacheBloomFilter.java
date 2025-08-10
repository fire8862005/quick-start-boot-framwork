package org.dw.cache.spi;

public interface CacheBloomFilter {
    boolean mightContain(String key);

    void put(String key);
}

