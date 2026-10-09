package org.dw.ratelimit;

import java.lang.annotation.*;

/** 同步 Spring Bean 方法限流；key 为 SpEL，其他字段支持配置占位符。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimit {

    String resource();

    String key() default "";

    /** 与 key 互斥；接口类型作为未指定解析器的标记。 */
    Class<? extends RateLimitKeyResolver> keyResolver() default RateLimitKeyResolver.class;

    String limit() default "${quick.start.boot.ratelimit.limit:100}";

    String window() default "${quick.start.boot.ratelimit.window:1s}";

}
