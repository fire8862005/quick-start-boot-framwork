package org.dw.cache.autoconfigure;

import org.dw.cache.config.CacheModuleProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Phase 0：自动装配骨架。
 * 仅提供一个可加载的配置类，后续 Phase 将逐步补充 Bean 定义与 SPI 接口实现。
 */
@AutoConfiguration
@EnableConfigurationProperties(CacheModuleProperties.class)
@ConditionalOnClass(name = "org.springframework.context.ApplicationContext")
@ConditionalOnProperty(prefix = "quick.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class CacheAutoConfiguration {

    /**
     * 健康探针占位 Bean，便于校验自动装配是否生效。
     */
    @Bean
    public MarkerBean cacheModuleMarkerBean() {
        return new MarkerBean();
    }

    public static final class MarkerBean {
        public String module() {
            return "quick-start-boot-cache";
        }
    }
}

