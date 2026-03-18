package org.dw.cache.sample.model;

import java.time.Instant;

/**
 * 示例库存快照。
 * <p>
 * 用于演示编程式 {@code QuickCacheGateway} 以及版本化键策略。
 */
public record SampleStockSnapshot(
        Long skuId,
        Integer stock,
        String source,
        Instant refreshedAt) {
}
