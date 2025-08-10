package org.dw.cache.autoconfigure;

import org.dw.cache.config.CacheLevel1Properties;
import org.dw.cache.config.CacheLevel2Properties;
import org.dw.cache.config.CachePolicyProperties;
import org.dw.cache.config.CacheWriteProperties;
import org.dw.cache.core.CacheClient;
import org.dw.cache.core.impl.CaffeineCacheClient;
import org.dw.cache.core.impl.L1InvalidationSubscriber;
import org.dw.cache.core.impl.NoopCacheClient;
import org.dw.cache.core.impl.RedisCacheClient;
import org.dw.cache.core.impl.WriteBehindCacheClient;
import org.dw.cache.manager.TwoLevelCacheManager;
import org.dw.cache.manager.impl.DefaultTwoLevelCacheManager;
import org.dw.cache.spi.CacheSerializer;
import org.dw.cache.writebehind.LocalWriteBehindQueue;
import org.dw.cache.writebehind.WriteBehindWorker;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Phase 2/3：L1 Caffeine 与 L2 Redis 客户端装配；默认组合为 TwoLevelCacheManager。
 * <p>
 * 此自动配置类负责初始化缓存客户端（L1 和 L2），并根据配置启用或禁用它们。
 * 同时支持写后端队列策略以提高写操作的性能。
 */
@AutoConfiguration
@EnableConfigurationProperties({
        CacheLevel1Properties.class,
        CacheLevel2Properties.class,
        CachePolicyProperties.class,
        CacheWriteProperties.class})
public class CacheClientAutoConfiguration {

    /**
     * 初始化 L1 缓存客户端。
     * 如果 L1 缓存被禁用，则返回一个 NoopCacheClient 实例。
     *
     * @param props L1 缓存配置属性
     * @return 配置好的 L1 缓存客户端
     */
    @Bean
    @ConditionalOnMissingBean(name = "l1CacheClient")
    public CacheClient l1CacheClient(CacheLevel1Properties props) {
        if (!props.isEnabled()) {
            return new NoopCacheClient();
        }
        return new CaffeineCacheClient(props.getMaximumSize(), props.getExpireAfterWrite());
    }

    /**
     * 初始化 L2 缓存客户端。
     * 如果 L2 缓存被禁用或 RedissonClient 未配置，则返回 NoopCacheClient 实例。
     *
     * @param redissonClient  Redisson 客户端实例
     * @param cacheSerializer 缓存序列化器
     * @param l2Props         L2 缓存配置属性
     * @return 配置好的 L2 缓存客户端
     */
    @Bean
    @ConditionalOnMissingBean(name = "l2CacheClient")
    public CacheClient l2CacheClient(RedissonClient redissonClient, CacheSerializer cacheSerializer, CacheLevel2Properties l2Props) {
        if (isL2Disabled(l2Props) || redissonClient == null) {
            return new NoopCacheClient();
        }
        return new RedisCacheClient(redissonClient, cacheSerializer);
    }

    /**
     * 创建 TwoLevelCacheManager 实例。
     *
     * @param l1CacheClient L1 缓存客户端
     * @param l2CacheClient L2 缓存客户端
     * @return 默认的 TwoLevelCacheManager 实例
     */
    @Bean
    @ConditionalOnMissingBean(TwoLevelCacheManager.class)
    public TwoLevelCacheManager twoLevelCacheManager(CacheClient l1CacheClient, CacheClient l2CacheClient) {
        return new DefaultTwoLevelCacheManager(l1CacheClient, l2CacheClient);
    }

    /**
     * 初始化 L1 缓存失效订阅者。
     * 只有在 L2 缓存启用的情况下才会创建此 Bean。
     *
     * @param redissonClient Redisson 客户端实例
     * @param policy         缓存策略属性
     * @param manager        TwoLevelCacheManager 实例
     * @param l2Props        L2 缓存配置属性
     * @return L1 失效订阅者实例
     */
    @Bean
    @ConditionalOnMissingBean
    public L1InvalidationSubscriber l1InvalidationSubscriber(RedissonClient redissonClient,
                                                             CachePolicyProperties policy,
                                                             TwoLevelCacheManager manager,
                                                             CacheLevel2Properties l2Props) {
        if (isL2Disabled(l2Props)) {
            return null;
        }
        return new L1InvalidationSubscriber(redissonClient, policy.getInvalidationTopic(), manager);
    }

    /**
     * 初始化本地写后端队列。
     *
     * @return 本地写后端队列实例
     */
    @Bean
    @ConditionalOnMissingBean
    public LocalWriteBehindQueue localWriteBehindQueue() {
        return new LocalWriteBehindQueue();
    }

    /**
     * 初始化写后端工作者。
     * 仅当写策略设置为 BEHIND 时才会创建此 Bean。
     *
     * @param queue         写后端队列
     * @param writeProps    写策略配置属性
     * @param l2CacheClient L2 缓存客户端
     * @return 写后端工作者实例
     */
    @Bean
    @ConditionalOnMissingBean
    public WriteBehindWorker writeBehindWorker(LocalWriteBehindQueue queue,
                                               CacheWriteProperties writeProps,
                                               CacheClient l2CacheClient) {
        if (writeProps.getStrategy() != CacheWriteProperties.Strategy.BEHIND) {
            return null;
        }
        return new WriteBehindWorker(queue, l2CacheClient, writeProps.getBehindInterval(), writeProps.getBehindBatch());
    }

    /**
     * 初始化带有写后端支持的 L2 缓存客户端。
     * 如果启用了写后端策略，则会在原有的 L2 Cache Client 基础上包裹一层 WriteBehindCacheClient。
     *
     * @param redissonClient  Redisson 客户端实例
     * @param cacheSerializer 缓存序列化器
     * @param l2Props         L2 缓存配置属性
     * @param writeProps      写策略配置属性
     * @param queue           写后端队列
     * @return 配置好的 L2 缓存客户端
     */
    @Bean(name = "l2CacheClient")
    @ConditionalOnMissingBean(name = "l2CacheClient")
    public CacheClient l2CacheClientWithWriteBehind(RedissonClient redissonClient,
                                                    CacheSerializer cacheSerializer,
                                                    CacheLevel2Properties l2Props,
                                                    CacheWriteProperties writeProps,
                                                    LocalWriteBehindQueue queue) {
        CacheClient base = l2CacheClient(redissonClient, cacheSerializer, l2Props);
        if (writeProps.getStrategy() == CacheWriteProperties.Strategy.BEHIND) {
            return new WriteBehindCacheClient(base, queue, cacheSerializer);
        }
        return base;
    }

    /**
     * 检查 L2 缓存是否被禁用。
     *
     * @param l2Props L2 缓存配置属性
     * @return 如果 L2 缓存被禁用，则返回 true；否则返回 false
     */
    private boolean isL2Disabled(CacheLevel2Properties l2Props) {
        return l2Props == null || !l2Props.isEnabled();
    }
}

