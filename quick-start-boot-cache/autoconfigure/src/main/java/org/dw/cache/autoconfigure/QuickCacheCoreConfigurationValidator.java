package org.dw.cache.autoconfigure;

import java.util.List;
import java.util.Map;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.core.CacheRemoteCapabilityDescriptor;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * 按策略逐模型校验远程能力的启动兜底校验器（仅依赖 core/api 类型，零可选技术栈引用）。
 * <p>
 * 对每条启用远程存储的策略，至少需要存在一个模型（自定义 Gateway，或同时满足远程存储与失效总线要求的默认 Gateway）可承载该策略，
 * 否则在启动期快速失败；注解静态绑定的具体模型由 {@link QuickCacheAnnotationValidator} 按对应模型严格校验，
 * 未绑定注解的默认模型程序化调用由对应 Gateway 在操作入口 fail-fast。
 */
public final class QuickCacheCoreConfigurationValidator implements SmartInitializingSingleton {

    private final QuickCacheProperties properties;

    private final List<CacheRemoteCapabilityDescriptor> capabilities;

    public QuickCacheCoreConfigurationValidator(QuickCacheProperties properties,
            List<CacheRemoteCapabilityDescriptor> capabilities) {
        this.properties = properties;
        this.capabilities = List.copyOf(capabilities);
    }

    @Override
    public void afterSingletonsInstantiated() {
        for (Map.Entry<String, QuickCacheProperties.PolicyProperties> entry : properties.getPolicies().entrySet()) {
            String policyName = entry.getKey();
            QuickCacheProperties.PolicyProperties policy = entry.getValue();
            if (!policy.isRemoteEnabled()) {
                continue;
            }
            boolean requiresInvalidation = policy.isInvalidationEnabled();
            boolean anyModelCanServe = capabilities.stream()
                .anyMatch(descriptor -> canServe(descriptor, requiresInvalidation));
            if (anyModelCanServe) {
                continue;
            }
            boolean anyRemoteCapable = capabilities.stream()
                .anyMatch(descriptor -> !descriptor.defaultGateway() || descriptor.remoteStoreAvailable());
            if (!anyRemoteCapable) {
                throw new CacheConfigurationException(
                        "缓存策略启用了远程存储，但容器中未装配任何可用的远程存储端口（请引入 quick-start-boot-cache-redisson-starter 或自定义 RemoteCacheStore）",
                        null, Map.of("policy", policyName));
            }
            throw new CacheConfigurationException("缓存策略同时启用了远程存储与失效广播，但容器中不存在任何单个模型同时具备可用远程存储与 CacheInvalidationBus",
                    null, Map.of("policy", policyName));
        }
    }

    private boolean canServe(CacheRemoteCapabilityDescriptor descriptor, boolean requiresInvalidation) {
        if (!descriptor.defaultGateway()) {
            return true;
        }
        if (!descriptor.remoteStoreAvailable()) {
            return false;
        }
        return !requiresInvalidation || descriptor.invalidationBusAvailable();
    }

}
