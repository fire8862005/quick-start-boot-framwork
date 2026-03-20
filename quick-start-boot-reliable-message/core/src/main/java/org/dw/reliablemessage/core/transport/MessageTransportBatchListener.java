package org.dw.reliablemessage.core.transport;

import org.dw.reliablemessage.core.listener.RegisteredListener;

/**
 * 传输层批量消息回调。
 */
@FunctionalInterface
public interface MessageTransportBatchListener {

    /**
     * 处理一批来自传输层的消息。
     *
     * @param listener 已注册监听器
     * @param batch    传输层批次
     */
    void onBatch(RegisteredListener listener, TransportMessageBatch batch);
}
