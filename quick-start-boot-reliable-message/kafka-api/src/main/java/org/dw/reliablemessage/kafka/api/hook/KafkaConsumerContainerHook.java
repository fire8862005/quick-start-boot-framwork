package org.dw.reliablemessage.kafka.api.hook;

import org.dw.reliablemessage.api.listener.ListenerDefinition;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;

/**
 * Kafka consumer 容器 Hook。
 * <p>
 * 这是 provider-specific 的受控 Hook。
 * 只有当统一主路径和 Kafka expert API 还覆盖不到某项容器级补充能力时，才建议使用。
 * <p>
 * 框架会在 Hook 执行后校验关键不变量，因此这里不允许改掉 topic、group、
 * clientIdPrefix、concurrency、ackMode、框架消息监听器和再均衡监听器。
 */
@FunctionalInterface
public interface KafkaConsumerContainerHook {

    /**
     * 定制 Kafka listener container。
     *
     * @param container  已创建的容器
     * @param definition 监听器定义
     */
    void customize(ConcurrentMessageListenerContainer<String, String> container,
                   ListenerDefinition definition);
}
