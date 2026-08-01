package org.dw.cache.autoconfigure;

import java.util.Map;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * 缓存基础设施启动校验器。
 */
public final class QuickCacheConfigurationValidator implements SmartInitializingSingleton {

    private final QuickCacheProperties properties;

    private final ObjectProvider<RedissonClient> redissonClient;

    public QuickCacheConfigurationValidator(QuickCacheProperties properties,
            ObjectProvider<RedissonClient> redissonClient) {
        this.properties = properties;
        this.redissonClient = redissonClient;
    }

    @Override
    public void afterSingletonsInstantiated() {
        boolean requiresRedis = properties.getPolicies()
            .values()
            .stream()
            .anyMatch(policy -> policy.isRemoteEnabled() || policy.isInvalidationEnabled());
        if (requiresRedis && redissonClient.getIfAvailable() == null) {
            throw new CacheConfigurationException("缓存策略启用了远程能力，但容器中不存在 RedissonClient", null, Map.of());
        }
    }

}
