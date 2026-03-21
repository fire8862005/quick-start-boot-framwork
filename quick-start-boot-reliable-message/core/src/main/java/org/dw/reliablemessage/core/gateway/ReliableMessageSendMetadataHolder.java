package org.dw.reliablemessage.core.gateway;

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
     * @param provider  provider 名称
     */
    public record SendMetadata(
            String publisher,
            String provider
    ) {
    }
}
