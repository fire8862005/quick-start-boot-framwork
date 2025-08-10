package org.dw.cache.aop.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CacheUpdateX {

    String namespace() default "";

    String entity() default "";

    String key();

    String version() default "";

    VersionStrategyType versionStrategy() default VersionStrategyType.FIXED;

    String attrs() default "";

    String ttl() default "";

    String condition() default "";   // 为 true 才执行 put
}

