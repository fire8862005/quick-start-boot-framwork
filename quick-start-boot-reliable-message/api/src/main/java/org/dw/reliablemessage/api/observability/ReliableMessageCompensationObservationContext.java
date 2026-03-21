package org.dw.reliablemessage.api.observability;

/**
 * 可靠消息补偿观测上下文。
 *
 * @param action     补偿动作
 * @param provider   provider 名称
 * @param topic      topic
 * @param type       业务类型
 * @param subtype    业务子类型
 * @param digest     digest
 * @param messageKey messageKey
 */
public record ReliableMessageCompensationObservationContext(
        String action,
        String provider,
        String topic,
        String type,
        String subtype,
        String digest,
        String messageKey
) {
}
