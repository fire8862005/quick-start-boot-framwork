package org.dw.cache.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.dw.cache.api.gateway.QuickCacheGateway;
import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheStoreResult;
import org.dw.cache.api.model.CacheValueType;
import org.dw.cache.api.port.CacheStore;
import org.dw.cache.api.port.LocalCacheStore;
import org.junit.jupiter.api.Test;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class QuickCacheAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
        .withUserConfiguration(TestConfiguration.class);

    @Test
    void shouldCreateGatewayAndLocalStoreWithoutRedisson() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(QuickCacheGateway.class);
            assertThat(context).hasBean("localCacheStore");
            assertThat(context).doesNotHaveBean("remoteCacheStore");
            assertThat(context.getBean("localCacheStore", CacheStore.class).storeName()).isEqualTo("caffeine");
        });
    }

    @Test
    void shouldCreateRemoteStoreWhenRedissonClientIsPresent() {
        contextRunner.withUserConfiguration(RedissonConfiguration.class).run(context -> {
            assertThat(context).hasSingleBean(RedissonClient.class);
            assertThat(context).hasBean("remoteCacheStore");
        });
    }

    @Test
    void shouldSupportRemoteOnlyMode() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, QuickCacheAutoConfiguration.class))
            .withPropertyValues("quick.cache.providers.local.type=none",
                    "quick.cache.policies.default.local-enabled=false")
            .withUserConfiguration(RedissonConfiguration.class)
            .run(context -> {
                assertThat(context).doesNotHaveBean("localCacheStore");
                assertThat(context).hasBean("remoteCacheStore");
            });
    }

    @Test
    void shouldRespectCustomLocalStoreBean() {
        contextRunner.withUserConfiguration(CustomStoreConfiguration.class)
            .run(context -> assertThat(context.getBean("localCacheStore", CacheStore.class).storeName())
                .isEqualTo("custom-local"));
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfiguration {

        @Bean
        SampleFacade sampleFacade(@Qualifier("localCacheStore") CacheStore localCacheStore) {
            return new SampleFacade(localCacheStore);
        }

    }

    static class SampleFacade {

        SampleFacade(CacheStore ignored) {
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class RedissonConfiguration {

        @Bean
        RedissonClient redissonClient() {
            RedissonClient redissonClient = mock(RedissonClient.class);
            @SuppressWarnings("unchecked")
            RTopic topic = mock(RTopic.class);
            when(redissonClient.getTopic(org.mockito.ArgumentMatchers.anyString())).thenReturn(topic);
            return redissonClient;
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class CustomStoreConfiguration {

        @Bean("localCacheStore")
        LocalCacheStore customLocalStore() {
            return new LocalCacheStore() {
                @Override
                public String storeName() {
                    return "custom-local";
                }

                @Override
                public CacheStoreResult get(String storageKey, CacheValueType<?> valueType) {
                    return CacheStoreResult.miss();
                }

                @Override
                public void put(String storageKey, CacheEntry entry, java.time.Duration ttl) {
                }

                @Override
                public void evict(String storageKey) {
                }
            };
        }

    }

}
