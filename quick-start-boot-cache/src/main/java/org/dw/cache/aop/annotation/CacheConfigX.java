package org.dw.cache.aop.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CacheConfigX {

    String namespace() default "";      // 类级默认 namespace

    String entity() default "";         // 类级默认 entity

    String defaultTtl() default "";     // 类级默认 TTL（ISO-8601 字符串）

    String defaultLogicalTtl() default "";   // 类级默认逻辑 TTL

    String defaultRefreshCooldown() default ""; // 类级默认刷新冷却

    VersionStrategyType defaultVersionStrategy() default VersionStrategyType.FIXED; // 类级默认版本策略
}

