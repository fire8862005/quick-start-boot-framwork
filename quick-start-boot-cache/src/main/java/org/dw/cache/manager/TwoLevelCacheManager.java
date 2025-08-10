package org.dw.cache.manager;

import org.dw.cache.core.CacheClient;

/**
 * 两级缓存管理器接口（Phase 1：仅定义结构）。
 */
public interface TwoLevelCacheManager {

    CacheClient level1();

    CacheClient level2();
}

