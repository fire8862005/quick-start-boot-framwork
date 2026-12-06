package org.dw.cache.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;

/**
 * 测试辅助：统一聚合 QuickCache 全部切片自动配置。
 */
public final class QuickCacheTestAutoConfigurations {

    public static final Class<?>[] ALL_CLASSES = { QuickCacheResilience4jAutoConfiguration.class,
            QuickCacheCodecAutoConfiguration.class, QuickCacheCaffeineAutoConfiguration.class,
            QuickCacheRedissonAutoConfiguration.class, QuickCacheCoreAutoConfiguration.class,
            QuickCacheReactiveAutoConfiguration.class, QuickCacheAnnotationAutoConfiguration.class,
            QuickCacheMetricsAutoConfiguration.class };

    public static AutoConfigurations all() {
        return AutoConfigurations.of(ALL_CLASSES);
    }

    public static AutoConfigurations withAop() {
        Class<?>[] classes = new Class<?>[ALL_CLASSES.length + 1];
        classes[0] = AopAutoConfiguration.class;
        System.arraycopy(ALL_CLASSES, 0, classes, 1, ALL_CLASSES.length);
        return AutoConfigurations.of(classes);
    }

    private QuickCacheTestAutoConfigurations() {
    }

}
