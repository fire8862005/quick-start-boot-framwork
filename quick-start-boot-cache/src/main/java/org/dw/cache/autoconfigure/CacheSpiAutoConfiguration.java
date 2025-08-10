package org.dw.cache.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.cache.config.CacheLevel2Properties;
import org.dw.cache.config.CachePolicyProperties;
import org.dw.cache.config.CacheRefreshProperties;
import org.dw.cache.config.CacheWriteProperties;
import org.dw.cache.config.rules.CacheRuleLocator;
import org.dw.cache.config.rules.CacheRuleProperties;
import org.dw.cache.core.CacheFacade;
import org.dw.cache.core.impl.TwoLevelCacheFacadeDynamic;
import org.dw.cache.manager.TwoLevelCacheManager;
import org.dw.cache.manager.impl.NoopTwoLevelCacheManager;
import org.dw.cache.metrics.CacheMetrics;
import org.dw.cache.refresh.BackgroundRefreshExecutor;
import org.dw.cache.spi.CacheBloomFilter;
import org.dw.cache.spi.CacheKeyGenerator;
import org.dw.cache.spi.CacheSerializer;
import org.dw.cache.spi.CacheVersionStrategy;
import org.dw.cache.spi.impl.DefaultKeyGenerator;
import org.dw.cache.spi.impl.GuavaBloomFilter;
import org.dw.cache.spi.impl.IncrementVersionStrategy;
import org.dw.cache.spi.impl.JacksonCacheSerializer;
import org.dw.cache.spi.impl.TimestampVersionStrategy;
import org.dw.cache.writebehind.LocalWriteBehindQueue;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Phase 1：SPI 默认实现与门面装配。
 */
@AutoConfiguration
@EnableConfigurationProperties({CachePolicyProperties.class, CacheRefreshProperties.class, CacheRuleProperties.class})
public class CacheSpiAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public CacheKeyGenerator cacheKeyGenerator() {
        return new DefaultKeyGenerator();
    }

    @Bean
    @ConditionalOnMissingBean
    public TwoLevelCacheManager twoLevelCacheManager() {
        return new NoopTwoLevelCacheManager();
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheFacade cacheFacade(TwoLevelCacheManager manager,
                                   CacheKeyGenerator keyGenerator,
                                   CachePolicyProperties policy,
                                   RedissonClient redissonClient,
                                   CacheBloomFilter bloomFilter,
                                   CacheRuleLocator ruleLocator,
                                   @org.springframework.lang.Nullable CacheMetrics metrics,
                                   @org.springframework.lang.Nullable LocalWriteBehindQueue queue,
                                   CacheSerializer serializer) {
        // Phase 8/9: 使用动态规则版本，并注入指标与写回组件
        return new TwoLevelCacheFacadeDynamic(manager, keyGenerator, ruleLocator, bloomFilter, redissonClient, metrics, queue, serializer);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheSerializer cacheSerializer(ObjectMapper objectMapper) {
        return new JacksonCacheSerializer(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheBloomFilter cacheBloomFilter(CachePolicyProperties policy) {
        return new GuavaBloomFilter(policy.getBloomExpectedInsertions(), policy.getBloomFalsePositiveProbability());
    }

    @Bean
    @ConditionalOnMissingBean
    public BackgroundRefreshExecutor backgroundRefreshExecutor(CacheRefreshProperties refreshProps) {
        return new BackgroundRefreshExecutor(refreshProps.getExecutorThreads());
    }

    @Bean
    @ConditionalOnMissingBean
    public CacheRuleLocator cacheRuleLocator(CacheRuleProperties ruleProps,
                                             CachePolicyProperties policy,
                                             CacheRefreshProperties refresh,
                                             CacheLevel2Properties l2,
                                             CacheWriteProperties write) {
        return new CacheRuleLocator(ruleProps, policy, refresh, l2, write);
    }

    @Bean(name = "timestampVersionStrategy")
    @ConditionalOnMissingBean(name = "timestampVersionStrategy")
    public CacheVersionStrategy timestampVersionStrategy() {
        return new TimestampVersionStrategy();
    }

    @Bean(name = "incrementVersionStrategy")
    @ConditionalOnMissingBean(name = "incrementVersionStrategy")
    public CacheVersionStrategy incrementVersionStrategy(RedissonClient redissonClient) {
        return new IncrementVersionStrategy(redissonClient);
    }
}

