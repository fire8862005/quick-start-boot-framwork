package org.dw.cache.sample.service;

import java.util.concurrent.CompletionStage;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheEvict;
import org.dw.cache.api.annotation.QuickCachePut;
import org.dw.cache.api.annotation.QuickCacheable;
import org.dw.cache.sample.model.SampleUserProfile;
import org.springframework.stereotype.Service;

/**
 * 示例注解缓存服务。
 * <p>
 * 这里集中演示：
 * - 同步 `@QuickCacheable`
 * - `CompletionStage` 风格 `@QuickCacheable`
 * - `@QuickCachePut`
 * - `@QuickCacheEvict`
 */
@Service
@QuickCacheConfig(cacheName = "sample-user", policy = "default")
public class SampleAnnotationCacheService {

    private final SampleUserRepository sampleUserRepository;

    public SampleAnnotationCacheService(SampleUserRepository sampleUserRepository) {
        this.sampleUserRepository = sampleUserRepository;
    }

    /**
     * 默认同步读透缓存示例。
     */
    @QuickCacheable(key = "#id", unless = "#result == null")
    public SampleUserProfile findUser(Long id) {
        return sampleUserRepository.loadById(id);
    }

    /**
     * 异步读透缓存示例。
     * <p>
     * 使用独立策略名，方便在配置里单独演示逻辑过期与刷新节流。
     */
    @QuickCacheable(cacheName = "sample-user-async", key = "#id", policy = "async-hot", unless = "#result == null")
    public CompletionStage<SampleUserProfile> findUserAsync(Long id) {
        return sampleUserRepository.loadByIdAsync(id);
    }

    /**
     * 写透缓存示例。
     */
    @QuickCachePut(key = "#result.id")
    public SampleUserProfile saveUser(Long id, String name) {
        return sampleUserRepository.save(id, name);
    }

    /**
     * 删除缓存示例。
     * <p>
     * 方法体里同时删除示例仓储，便于观察删缓存后的重新加载效果。
     */
    @QuickCacheEvict(key = "#id")
    public void deleteUser(Long id) {
        sampleUserRepository.delete(id);
    }
}
