package org.dw.idempotent;

import java.lang.annotation.*;

/** 同步 Spring Bean 方法防重；通过 SpEL 或类型化解析器显式提供业务标识。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {

    String resource();

    String key() default "";

    /** 与 key 互斥；接口类型作为未指定解析器的标记。 */
    Class<? extends IdempotentKeyResolver> keyResolver() default IdempotentKeyResolver.class;

    String processingTimeout() default "${quick.start.boot.idempotent.processing-timeout:30s}";

    String retention() default "${quick.start.boot.idempotent.retention:24h}";

}
