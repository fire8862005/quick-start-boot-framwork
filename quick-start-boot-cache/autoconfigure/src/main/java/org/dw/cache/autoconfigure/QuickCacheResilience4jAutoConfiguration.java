package org.dw.cache.autoconfigure;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;

import org.dw.cache.autoconfigure.config.QuickCacheProperties;
import org.dw.cache.autoconfigure.support.Resilience4jCacheGuard;
import org.dw.cache.core.guard.CacheGuard;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Resilience4j 缓存保护器自动装配。
 */
@AutoConfiguration(before = QuickCacheCoreAutoConfiguration.class)
@ConditionalOnQuickCacheEnabled
@ConditionalOnClass({ RateLimiterRegistry.class, CircuitBreakerRegistry.class })
@ConditionalOnProperty(prefix = "quick.cache.resilience", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(QuickCacheProperties.class)
public class QuickCacheResilience4jAutoConfiguration {

    @Bean
    @ConditionalOnBean({ RateLimiterRegistry.class, CircuitBreakerRegistry.class })
    @ConditionalOnMissingBean(CacheGuard.class)
    public CacheGuard resilience4jCacheGuard(RateLimiterRegistry rateLimiterRegistry,
            CircuitBreakerRegistry circuitBreakerRegistry, QuickCacheProperties properties) {
        return new Resilience4jCacheGuard(rateLimiterRegistry, circuitBreakerRegistry,
                properties.getResilience().isStrict());
    }

}
