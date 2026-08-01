package org.dw.cache.api.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明读透缓存操作。
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface QuickCacheable {

    /**
     * 缓存名称，用于标识业务缓存域。
     */
    String cacheName() default "";

    /**
     * 缓存键表达式。
     */
    String key();

    /**
     * 命名策略，未设置时取类级默认或全局 default。
     */
    String policy() default "";

    /**
     * 前置条件，表达式返回 true 才启用缓存。
     */
    String condition() default "";

    /**
     * 后置条件，表达式返回 true 时不写入缓存。
     */
    String unless() default "";

}
