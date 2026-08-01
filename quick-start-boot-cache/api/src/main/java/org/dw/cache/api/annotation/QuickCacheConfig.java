package org.dw.cache.api.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明类级缓存默认配置。
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface QuickCacheConfig {

    /**
     * 默认缓存名称。
     */
    String cacheName() default "";

    /**
     * 默认命名策略。
     */
    String policy() default "";

}
