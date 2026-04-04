package org.dw.ai.api.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记工具参数说明，帮助模型理解字段语义。
 */
@Documented
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface AgentToolParam {

    /**
     * 参数说明。
     */
    String description();

    /**
     * 是否必填。
     */
    boolean required() default true;

}
