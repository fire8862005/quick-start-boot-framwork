package org.dw.cache.spi.impl;

import java.nio.charset.StandardCharsets;

import com.google.common.hash.BloomFilter;
import com.google.common.hash.Funnels;

import org.dw.cache.spi.CacheBloomFilter;

public class GuavaBloomFilter implements CacheBloomFilter {

    private final BloomFilter<CharSequence> delegate;

    public GuavaBloomFilter(long expectedInsertions, double fpp) {
        this.delegate = BloomFilter.create(Funnels.stringFunnel(StandardCharsets.UTF_8), expectedInsertions, fpp);
    }

    @Override
    public boolean mightContain(String key) {
        return delegate.mightContain(key);
    }

    @Override
    public void put(String key) {
        delegate.put(key);
    }
}

