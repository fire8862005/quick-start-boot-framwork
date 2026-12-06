package org.dw.cache.autoconfigure;

import java.util.List;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.dw.cache.api.gateway.QuickAsyncCacheGateway;
import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.core.AsyncCacheInvocationExecutor;
import org.dw.cache.core.CacheInvocationAdapter;
import org.dw.cache.core.CacheOperationExecutor;
import org.dw.cache.core.CachePolicyResolver;
import org.dw.cache.core.SyncCacheInvocationExecutor;
import org.dw.cache.core.guard.CacheGuard;
import org.dw.cache.core.metadata.CacheMetadataResolver;
import org.dw.cache.core.metadata.SpelValueEvaluator;
import org.dw.cache.reactive.QuickReactiveCacheGateway;
import org.dw.cache.reactive.ReactiveCacheInvocationExecutor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.publisher.Mono;

/**
 * 注解切面与启动期注解校验自动装配（Reactive 适配器隔离在受条件保护的静态内部配置中）。
 */
@AutoConfiguration(after = { QuickCacheCoreAutoConfiguration.class, QuickCacheReactiveAutoConfiguration.class })
@ConditionalOnQuickCacheEnabled
@ConditionalOnClass({ Aspect.class, ProceedingJoinPoint.class })
@ConditionalOnProperty(prefix = "quick.cache.annotation", name = "enabled", havingValue = "true", matchIfMissing = true)
public class QuickCacheAnnotationAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public CacheMetadataResolver cacheMetadataResolver() {
        return new CacheMetadataResolver();
    }

    @Bean
    @ConditionalOnMissingBean
    public SpelValueEvaluator spelValueEvaluator() {
        return new SpelValueEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean
    public SyncCacheInvocationExecutor syncAdapter(QuickCacheGateway gateway, CacheMetadataResolver metadata,
            SpelValueEvaluator evaluator, CacheGuard guard, CachePolicyResolver policyResolver) {
        return new SyncCacheInvocationExecutor(gateway, metadata, evaluator, guard, policyResolver);
    }

    @Bean
    @ConditionalOnMissingBean
    public AsyncCacheInvocationExecutor asyncAdapter(QuickAsyncCacheGateway gateway, CacheMetadataResolver metadata,
            SpelValueEvaluator evaluator, CacheGuard guard, CachePolicyResolver policyResolver) {
        return new AsyncCacheInvocationExecutor(gateway, metadata, evaluator, guard, policyResolver);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({ Mono.class, QuickReactiveCacheGateway.class })
    static class ReactiveAnnotationConfiguration {

        @Bean
        @ConditionalOnBean(QuickReactiveCacheGateway.class)
        @ConditionalOnMissingBean
        public ReactiveCacheInvocationExecutor reactiveAdapter(QuickReactiveCacheGateway gateway,
                CacheMetadataResolver metadata, SpelValueEvaluator evaluator, CachePolicyResolver policyResolver) {
            return new ReactiveCacheInvocationExecutor(gateway, metadata, evaluator, policyResolver);
        }

    }

    @Bean
    @ConditionalOnMissingBean
    public CacheOperationExecutor operationExecutor(List<CacheInvocationAdapter> adapters) {
        return new CacheOperationExecutor(adapters);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheAspect quickCacheAspect(CacheOperationExecutor executor) {
        return new QuickCacheAspect(executor);
    }

    @Bean
    @ConditionalOnMissingBean
    public QuickCacheAnnotationValidator quickCacheAnnotationValidator(ConfigurableListableBeanFactory beanFactory,
            CacheMetadataResolver metadata, SpelValueEvaluator evaluator, List<CacheInvocationAdapter> adapters,
            CachePolicyResolver policyResolver) {
        return new QuickCacheAnnotationValidator(beanFactory, metadata, evaluator, adapters, policyResolver);
    }

}
