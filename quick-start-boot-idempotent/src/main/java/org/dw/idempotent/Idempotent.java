package org.dw.idempotent;

import java.lang.annotation.*;

/** 同步 Spring Bean 方法防重；key 必须显式提供 SpEL 业务标识。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {

    String resource();

    String key();

    String processingTimeout() default "${quick.start.boot.idempotent.processing-timeout:30s}";

    String retention() default "${quick.start.boot.idempotent.retention:24h}";

}
