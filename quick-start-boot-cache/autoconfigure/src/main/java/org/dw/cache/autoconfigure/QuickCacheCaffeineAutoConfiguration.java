package org.dw.cache.autoconfigure;

import com.github.benmanes.caffeine.cache.Caffeine;

import org.dw.cache.api.port.CacheRefreshWindow;
import org.dw.cache.api.port.LocalCacheStore;
import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.store.caffeine.CaffeineCacheStore;
import org.dw.cache.store.caffeine.CaffeineRefreshWindow;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Caffeine 本地缓存存储自动装配。
 */
@AutoConfiguration(before = QuickCacheCoreAutoConfiguration.class)
@ConditionalOnQuickCacheEnabled
@ConditionalOnClass({ Caffeine.class, CaffeineCacheStore.class })
@EnableConfigurationProperties(QuickCacheProperties.class)
public class QuickCacheCaffeineAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(LocalCacheStore.class)
    @ConditionalOnProperty(prefix = "quick.cache.providers.local", name = "type", havingValue = "caffeine",
            matchIfMissing = true)
    public CaffeineCacheStore localCacheStore(QuickCacheProperties properties) {
        return new CaffeineCacheStore(properties.getProviders().getCaffeine().getMaximumSize(),
                properties.getProviders().getCaffeine().getExpireAfterWrite());
    }

    @Bean
    @ConditionalOnMissingBean(CacheRefreshWindow.class)
    public CacheRefreshWindow cacheRefreshWindow(QuickCacheProperties properties) {
        int maximumInflight = properties.getPolicies()
            .values()
            .stream()
            .mapToInt(QuickCacheProperties.PolicyProperties::getMaximumInflight)
            .max()
            .orElse(10_000);
        return new CaffeineRefreshWindow(maximumInflight);
    }

}
