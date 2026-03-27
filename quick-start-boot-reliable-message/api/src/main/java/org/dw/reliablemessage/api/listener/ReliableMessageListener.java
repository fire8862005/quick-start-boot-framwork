package org.dw.reliablemessage.api.listener;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 可靠消息监听注解。
 * <p>
 * 标注该注解的方法所在 Bean 会被框架当成消费监听器 Bean。
 * 默认 Spring 单例 Bean 在运行时可能被并发调用，主要并发来源包括：
 * 1. 订阅并发度 {@code subscriptions.<name>.concurrency}；
 * 2. 消费运行时业务线程池并发；
 * 3. 同一 consumer group 下的多实例横向扩容。
 * <p>
 * 因此监听方法应按“可重入、线程安全”来编写，推荐：
 * <ul>
 *     <li>监听 Bean 保持无状态，只依赖参数、局部变量与线程安全组件；</li>
 *     <li>需要持久状态时优先落到数据库、Redis 等外部存储；</li>
 *     <li>避免在 Bean 成员变量中保存本次消息的临时状态、可变缓存或内存批次。</li>
 * </ul>
 * 即使把 {@code concurrency} 设为 {@code 1}，单实例内仍可能因为批次分发到业务线程池而出现并发处理；
 * 如需尽量收紧单实例并发，应同时评估 {@code consumer.business-executor-threads}，
 * 但这只能作为运行时收敛手段，不应替代线程安全设计。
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
