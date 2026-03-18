package org.dw.cache.sample.controller;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.model.QuickCacheEventType;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.sample.model.SampleStockSnapshot;
import org.dw.cache.sample.model.SampleUserProfile;
import org.dw.cache.sample.service.SampleAnnotationCacheService;
import org.dw.cache.sample.service.SampleCacheEventStore;
import org.dw.cache.sample.service.SampleGatewayCacheService;
import org.dw.cache.sample.service.SampleStockRepository;
import org.dw.cache.sample.service.SampleUserRepository;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * QuickCache 示例控制器。
 * <p>
 * 这些接口故意把“注解式缓存”“编程式网关”“事件观测”拆成几个独立入口，
 * 方便你一条条请求观察框架效果。
 */
@RestController
@RequestMapping("/sample/cache")
public class QuickCacheSampleController {

    private final QuickCacheProperties quickCacheProperties;
    private final SampleAnnotationCacheService sampleAnnotationCacheService;
    private final SampleGatewayCacheService sampleGatewayCacheService;
    private final SampleUserRepository sampleUserRepository;
    private final SampleStockRepository sampleStockRepository;
    private final SampleCacheEventStore sampleCacheEventStore;

    public QuickCacheSampleController(QuickCacheProperties quickCacheProperties,
                                      SampleAnnotationCacheService sampleAnnotationCacheService,
                                      SampleGatewayCacheService sampleGatewayCacheService,
                                      SampleUserRepository sampleUserRepository,
                                      SampleStockRepository sampleStockRepository,
                                      SampleCacheEventStore sampleCacheEventStore) {
        this.quickCacheProperties = quickCacheProperties;
        this.sampleAnnotationCacheService = sampleAnnotationCacheService;
        this.sampleGatewayCacheService = sampleGatewayCacheService;
        this.sampleUserRepository = sampleUserRepository;
        this.sampleStockRepository = sampleStockRepository;
        this.sampleCacheEventStore = sampleCacheEventStore;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("sampleName", "quick-cache-sample");
        summary.put("instanceId", quickCacheProperties.getInstanceId());
        summary.put("policies", quickCacheProperties.getPolicies().keySet());
        summary.put("supportedEventTypes", java.util.Arrays.stream(QuickCacheEventType.values()).map(Enum::name).toList());
        summary.put("userRepositoryStats", sampleUserRepository.stats());
        summary.put("stockRepositoryStats", sampleStockRepository.stats());
        summary.put("recommendedFlow", "先调 /users/{id}，再重复调一次看回源次数；然后试 /users/{id}/async 和 /stocks/{id}");
        return summary;
    }

    @GetMapping("/users/{id}")
    public SampleUserProfile getUser(@PathVariable Long id) {
        return sampleAnnotationCacheService.findUser(id);
    }

    @GetMapping("/users/{id}/async")
    public CompletionStage<SampleUserProfile> getUserAsync(@PathVariable Long id) {
        return sampleAnnotationCacheService.findUserAsync(id);
    }

    @PostMapping("/users/{id}")
    public SampleUserProfile saveUser(@PathVariable Long id, @RequestParam String name) {
        return sampleAnnotationCacheService.saveUser(id, name);
    }

    @DeleteMapping("/users/{id}")
    public Map<String, Object> deleteUser(@PathVariable Long id) {
        sampleAnnotationCacheService.deleteUser(id);
        return Map.of("message", "用户已从示例仓储删除，并执行对应缓存失效", "id", id);
    }

    @GetMapping("/stocks/{skuId}")
    public SampleStockSnapshot getOrLoadStock(@PathVariable Long skuId) {
        return sampleGatewayCacheService.getOrLoadStock(skuId);
    }

    @GetMapping("/stocks/{skuId}/peek")
    public Object getStockFromCacheOnly(@PathVariable Long skuId) {
        return sampleGatewayCacheService.getOnlyCache(skuId).orElse(null);
    }

    @PostMapping("/stocks/{skuId}")
    public SampleStockSnapshot putStock(@PathVariable Long skuId, @RequestBody Map<String, Object> request) {
        Integer stock = (Integer) request.get("stock");
        if (stock == null) {
            throw new IllegalArgumentException("请求体里必须提供整数 stock");
        }
        return sampleGatewayCacheService.putStock(skuId, stock);
    }

    @DeleteMapping("/stocks/{skuId}")
    public Map<String, Object> evictStock(@PathVariable Long skuId) {
        sampleGatewayCacheService.evictStock(skuId);
        return Map.of("message", "库存缓存已失效，但示例仓储数据仍保留", "skuId", skuId);
    }

    @GetMapping("/events")
    public Object events() {
        return sampleCacheEventStore.snapshot();
    }

    @DeleteMapping("/events")
    public Map<String, Object> clearEvents() {
        sampleCacheEventStore.clear();
        return Map.of("message", "已清空最近缓存事件记录");
    }
}
