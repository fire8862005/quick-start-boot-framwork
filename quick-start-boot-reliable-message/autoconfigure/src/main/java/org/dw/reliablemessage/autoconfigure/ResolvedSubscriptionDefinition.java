package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;

/**
 * 已解析完成的逻辑订阅定义。
 *
 * @param topic          目标 topic
 * @param group          Kafka consumer group
 * @param clientIdPrefix Kafka client.id 前缀
 * @param concurrency    有效并发度
 * @param timeout        有效业务超时
 */
public record ResolvedSubscriptionDefinition(
        String topic,
        String group,
        String clientIdPrefix,
        Integer concurrency,
        Duration timeout
) {
}
