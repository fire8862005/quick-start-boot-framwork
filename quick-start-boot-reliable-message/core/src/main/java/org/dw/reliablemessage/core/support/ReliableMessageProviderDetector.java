package org.dw.reliablemessage.core.support;

import org.dw.reliablemessage.api.constant.ReliableMessageProviders;

/**
 * 可靠消息 provider 识别工具。
 */
public final class ReliableMessageProviderDetector {

    private ReliableMessageProviderDetector() {
    }

    /**
     * 按当前 topic / subscriptionType 形态粗略识别 provider。
     *
     * @param topic            topic
     * @param subscriptionType subscriptionType
     * @return provider 名称
     */
    public static String detect(String topic, String subscriptionType) {
        String normalizedTopic = topic == null ? "" : topic.trim();
        String normalizedSubscriptionType = subscriptionType == null ? "" : subscriptionType.trim();
        if (normalizedTopic.startsWith("rabbitmq://")) {
            return ReliableMessageProviders.RABBITMQ;
        }
        if (normalizedTopic.startsWith("rocketmq://")) {
            return ReliableMessageProviders.ROCKETMQ;
        }
        if (normalizedTopic.startsWith("persistent://") || normalizedTopic.startsWith("non-persistent://")
                || !normalizedSubscriptionType.isBlank()) {
            return ReliableMessageProviders.PULSAR;
        }
        return ReliableMessageProviders.KAFKA;
    }
}
