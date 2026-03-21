package org.dw.reliablemessage.api.observability;

/**
 * 可靠消息消费观测上下文。
 *
 * @param mode         消费模式
 * @param provider     provider 名称
 * @param subscription 逻辑订阅名
 * @param listenerId   监听器 id
 * @param topic        topic
 * @param group        group / subscription-name
 */
public record ReliableMessageConsumeObservationContext(
        String mode,
        String provider,
        String subscription,
        String listenerId,
        String topic,
        String group
) {
}
