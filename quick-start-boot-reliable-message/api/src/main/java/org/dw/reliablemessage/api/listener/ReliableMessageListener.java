package org.dw.reliablemessage.api.listener;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 可靠消息监听注解。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ReliableMessageListener {

    /**
     * 监听器唯一标识。
     */
    String id() default "";

    /**
     * 订阅主题。
     */
    String topic();

    /**
     * 消费组。
     */
    String group();

    /**
     * 并发度。
     */
    int concurrency() default 1;

    /**
     * 单条消息处理超时时间，单位毫秒。
     */
    long timeoutMs() default 25000L;

    /**
     * 载荷类型。
     * <p>
     * 当方法参数无法直接推断业务载荷类型时，必须显式声明。
     */
    Class<?> payloadType() default Object.class;
}
