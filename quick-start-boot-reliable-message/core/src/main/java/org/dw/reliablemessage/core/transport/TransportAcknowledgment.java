package org.dw.reliablemessage.core.transport;

/**
 * 传输层批量确认接口。
 */
public interface TransportAcknowledgment {

    /**
     * 确认当前批次中的全部已处理消息。
     */
    void acknowledgeAll();

    /**
     * 当前 provider 是否支持批内前缀确认。
     * <p>
     * 不支持前缀确认的 provider 必须保持单消息批次，避免框架误把部分提交语义扩大成整批确认。
     */
    default boolean supportsPrefixAcknowledge() {
        return false;
    }

    /**
     * 确认当前批次中到指定索引为止的消息，包含该索引。
     *
     * @param index 批次内索引
     */
    default void acknowledgePrefix(int index) {
        if (index == 0) {
            acknowledgeAll();
            return;
        }
        throw new UnsupportedOperationException("当前 provider 不支持批内前缀 ack");
    }
}
