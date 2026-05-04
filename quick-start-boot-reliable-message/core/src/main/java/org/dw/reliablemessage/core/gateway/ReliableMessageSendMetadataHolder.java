package org.dw.reliablemessage.core.gateway;

import java.time.Duration;

/**
 * 发送侧观测元数据线程上下文。
 */
public final class ReliableMessageSendMetadataHolder {

    private static final ThreadLocal<SendMetadata> HOLDER = new ThreadLocal<>();

    private ReliableMessageSendMetadataHolder() {
    }

    public static void set(SendMetadata metadata) {
        HOLDER.set(metadata);
    }

    public static SendMetadata get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }

    /**
     * 发送观测元数据。
     *
     * @param publisher 逻辑发布器名
     * @param provider provider 名称
     * @param readyResendDelay publisher 级 READY 重发等待快照
     * @param deadAfter publisher 级死信时长快照
     * @param maxRetryTimes publisher 级最大重试次数快照
     */
    public record SendMetadata(
            String publisher,
            String provider,
            Duration readyResendDelay,
            Duration deadAfter,
            Integer maxRetryTimes
    ) {
        public SendMetadata(String publisher, String provider) {
            this(publisher, provider, null, null, null);
        }
    }
}
