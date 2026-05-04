package org.dw.reliablemessage.autoconfigure;

import java.time.Duration;

/**
 * 已解析完成的逻辑发布器定义。
 *
 * @param topic        目标 topic
 * @param type         业务类型
 * @param subtype      业务子类型
 * @param sourceSystem 来源系统
 * @param publisherName 逻辑发布器名
 * @param businessDigestTemplate 业务幂等模板
 * @param strictBusinessDigest 是否要求显式 businessDigest 模板
 * @param syncTimeout  有效同步超时
 * @param readyResendDelay 发送时固定的 READY 补偿等待时间
 * @param deadAfter 发送时固定的死信时长
 * @param maxRetryTimes 发送时固定的最大重试次数
 */
public record ResolvedPublisherDefinition(
        String topic,
        String type,
        String subtype,
        String sourceSystem,
        String publisherName,
        String businessDigestTemplate,
        boolean strictBusinessDigest,
        Duration syncTimeout,
        Duration readyResendDelay,
        Duration deadAfter,
        Integer maxRetryTimes
) {
}
