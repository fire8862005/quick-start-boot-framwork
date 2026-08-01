package org.dw.cache.sample;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * QuickCache 示例应用入口。
 * <p>
 * Sample 自身不手工装配缓存基础设施，所有缓存能力都通过 starter 自动配置接入。
 */
@SpringBootApplication
public class QuickCacheSampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(QuickCacheSampleApplication.class, args);
    }

}
