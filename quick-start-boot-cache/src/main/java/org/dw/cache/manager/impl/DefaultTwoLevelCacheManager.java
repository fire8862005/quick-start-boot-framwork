package org.dw.cache.manager.impl;

import org.dw.cache.core.CacheClient;
import org.dw.cache.manager.TwoLevelCacheManager;

public class DefaultTwoLevelCacheManager implements TwoLevelCacheManager {

    private final CacheClient l1;
    private final CacheClient l2;

    public DefaultTwoLevelCacheManager(CacheClient l1, CacheClient l2) {
        this.l1 = l1;
        this.l2 = l2;
    }

    @Override
    public CacheClient level1() {
        return l1;
    }

    @Override
    public CacheClient level2() {
        return l2;
    }
}

