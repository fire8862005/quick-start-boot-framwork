package org.dw.cache.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.cache.api.port.CacheCodec;
import org.dw.cache.autoconfigure.support.JacksonCacheCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Jackson 缓存编解码器自动装配（仅在类路径存在 Jackson 时生效）。
 */
@AutoConfiguration(
        afterName = { "org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration",
                "quick.start.boot.json.autoconfigure.JsonAutoConfiguration" },
        before = QuickCacheRedissonAutoConfiguration.class)
@ConditionalOnQuickCacheEnabled
@ConditionalOnClass(ObjectMapper.class)
public class QuickCacheCodecAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(CacheCodec.class)
    public CacheCodec cacheCodec(ObjectProvider<ObjectMapper> provider) {
        return new JacksonCacheCodec(provider.getIfAvailable(ObjectMapper::new));
    }

}
