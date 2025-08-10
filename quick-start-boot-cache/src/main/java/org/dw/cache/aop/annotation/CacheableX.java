package org.dw.cache.aop.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CacheableX {

    String namespace() default "";   // 业务命名空间

    String entity() default "";      // 实体名，如 User

    String key();                     // SpEL 表达式，作为 id，如 "#id" 或 "#p0"

    String version() default "";     // 可选 SpEL，返回字符串

    VersionStrategyType versionStrategy() default VersionStrategyType.FIXED; // 版本策略

    String attrs() default "";       // 可选 SpEL，返回 Map<String,Object>

    String ttl() default "";         // ISO-8601 Duration，如 "PT5M"；为空使用默认

    String logicalTtl() default "";  // 逻辑过期 TTL；到期返回旧值并后台刷新

    String refreshCooldown() default ""; // 刷新冷却时间，防抖

    String condition() default "";   // 命中缓存前置条件，SpEL 为 true 才执行缓存逻辑

    String unless() default "";      // 返回后判断，true 则不落盘缓存（可用 #result）
}

