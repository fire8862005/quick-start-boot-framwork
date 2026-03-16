package org.dw.cache.api.model;

import java.time.Duration;

/**
 * 缓存存储读取结果。
 *
 * @param entry        缓存条目
 * @param remainingTtl 存储层剩余 TTL；未知时为 null
 */
public record CacheStoreValue(CacheEntry entry, Duration remainingTtl) {
}
