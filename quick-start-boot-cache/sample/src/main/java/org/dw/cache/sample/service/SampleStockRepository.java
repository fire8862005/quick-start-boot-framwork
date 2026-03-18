package org.dw.cache.sample.service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.sample.model.SampleStockSnapshot;
import org.springframework.stereotype.Component;

/**
 * 示例库存仓储。
 * <p>
 * 用于演示编程式网关与版本化键，不直接依赖注解 AOP。
 */
@Component
public class SampleStockRepository {

    private final ConcurrentHashMap<Long, Integer> stocks = new ConcurrentHashMap<>();
    private final AtomicInteger loadCount = new AtomicInteger();
    private final AtomicInteger saveCount = new AtomicInteger();

    public SampleStockRepository() {
        stocks.put(1001L, 18);
        stocks.put(1002L, 32);
    }

    public SampleStockSnapshot load(Long skuId) {
        loadCount.incrementAndGet();
        Integer stock = stocks.get(skuId);
        if (stock == null) {
            return null;
        }
        return new SampleStockSnapshot(skuId, stock, "repository-load", Instant.now());
    }

    public SampleStockSnapshot save(Long skuId, Integer stock) {
        saveCount.incrementAndGet();
        stocks.put(skuId, stock);
        return new SampleStockSnapshot(skuId, stock, "repository-save", Instant.now());
    }

    public void delete(Long skuId) {
        stocks.remove(skuId);
    }

    public Map<String, Object> stats() {
        return Map.of(
                "loadCount", loadCount.get(),
                "saveCount", saveCount.get(),
                "knownStocks", stocks.size());
    }

    /**
     * 仅供测试使用：重置示例库存与计数器。
     */
    public void resetForTest() {
        stocks.clear();
        stocks.put(1001L, 18);
        stocks.put(1002L, 32);
        loadCount.set(0);
        saveCount.set(0);
    }
}
