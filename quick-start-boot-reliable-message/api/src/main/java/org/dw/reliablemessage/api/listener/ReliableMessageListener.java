package org.dw.reliablemessage.api.listener;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 可靠消息监听注解。
 */
@Target({ElementType.METHOD, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ReliableMessageListener {

    /**
     * 监听器唯一标识。
     */
    String id() default "";

    /**
     * 命名订阅配置名。
     * <p>
     * 注解模式统一通过
     * {@code quick.reliable-message.subscriptions.<name>}
     * 与 {@code quick.reliable-message.kafka.subscriptions.<name>}
     * 共同解析 Kafka 订阅元数据。
     */
    String subscription();

    /**
     * 载荷类型。
     * <p>
     * 当方法参数无法直接推断业务载荷类型时，必须显式声明。
     * 例如单参数写成 {@code ReliableMessage<?> message}、
     * 使用原始类型或通配符泛型时，都需要通过该属性兜底。
     */
    Class<?> payloadType() default Object.class;
}
