package org.dw.cache.sample.service;

import java.util.Optional;

import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CacheKey;
import org.dw.cache.api.model.QuickCacheEvictRequest;
import org.dw.cache.api.model.QuickCacheGetRequest;
import org.dw.cache.api.model.QuickCacheLoadRequest;
import org.dw.cache.api.model.QuickCachePutRequest;
import org.dw.cache.sample.model.SampleStockSnapshot;
import org.springframework.stereotype.Service;

/**
 * 示例编程式缓存服务。
 * <p>
 * 用于演示业务不走 AOP 注解时，如何直接使用 {@link QuickCacheGateway}。
 */
@Service
public class SampleGatewayCacheService {

    private static final String STOCK_CACHE = "sample-stock";
    private static final String VERSIONED_POLICY = "versioned";

    private final QuickCacheGateway quickCacheGateway;
    private final SampleStockRepository sampleStockRepository;

    public SampleGatewayCacheService(QuickCacheGateway quickCacheGateway,
                                     SampleStockRepository sampleStockRepository) {
        this.quickCacheGateway = quickCacheGateway;
        this.sampleStockRepository = sampleStockRepository;
    }

    public SampleStockSnapshot getOrLoadStock(Long skuId) {
        return quickCacheGateway.getOrLoad(
                new QuickCacheLoadRequest<>(new CacheKey(STOCK_CACHE, String.valueOf(skuId)), VERSIONED_POLICY, SampleStockSnapshot.class),
                () -> sampleStockRepository.load(skuId));
    }

    public Optional<SampleStockSnapshot> getOnlyCache(Long skuId) {
        return quickCacheGateway.get(
                new QuickCacheGetRequest<>(new CacheKey(STOCK_CACHE, String.valueOf(skuId)), VERSIONED_POLICY, SampleStockSnapshot.class));
    }

    public SampleStockSnapshot putStock(Long skuId, Integer stock) {
        SampleStockSnapshot snapshot = sampleStockRepository.save(skuId, stock);
        quickCacheGateway.put(new QuickCachePutRequest<>(
                new CacheKey(STOCK_CACHE, String.valueOf(skuId)),
                VERSIONED_POLICY,
                snapshot));
        return snapshot;
    }

    public void evictStock(Long skuId) {
        quickCacheGateway.evict(new QuickCacheEvictRequest(
                new CacheKey(STOCK_CACHE, String.valueOf(skuId)),
                VERSIONED_POLICY));
    }
}
