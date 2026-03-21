package org.dw.reliablemessage.api.observability;

/**
 * 可靠消息发送观测上下文。
 *
 * @param mode       发送模式
 * @param provider   provider 名称
 * @param publisher  逻辑发布器名
 * @param topic      topic
 * @param type       业务类型
 * @param subtype    业务子类型
 * @param digest     digest
 * @param messageKey messageKey
 */
public record ReliableMessageSendObservationContext(
        String mode,
        String provider,
        String publisher,
        String topic,
        String type,
        String subtype,
        String digest,
        String messageKey
) {
}
