package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;

import org.dw.reliablemessage.api.listener.ConsumerFailurePolicy;
import org.dw.reliablemessage.api.listener.ConsumerRetryOptions;

/**
 * 已解析完成的逻辑订阅定义。
 *
 * @param topic          目标 topic
 * @param group          当前 provider 的消费身份；Kafka 下是 group，Pulsar 下映射为 subscription-name
 * @param clientIdPrefix provider-specific client 标识前缀；Kafka 常用，Pulsar 可为空
 * @param subscriptionType provider-specific 订阅类型；Kafka 为空，Pulsar 对应 subscription-type
 * @param concurrency    有效并发度
 * @param timeout        有效业务超时
 * @param failurePolicy  消费失败时对连续区间 ack 的处理策略
 * @param retryOptions   应用侧重试参数
 * @param retryConfigured 用户是否显式配置了 retry 节点
 */
public record ResolvedSubscriptionDefinition(
        String topic,
        String group,
        String clientIdPrefix,
        String subscriptionType,
        Integer concurrency,
        Duration timeout,
        ConsumerFailurePolicy failurePolicy,
        ConsumerRetryOptions retryOptions,
        boolean retryConfigured
) {
}
