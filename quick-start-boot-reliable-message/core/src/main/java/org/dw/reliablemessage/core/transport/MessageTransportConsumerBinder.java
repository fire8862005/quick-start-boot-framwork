package org.dw.reliablemessage.core.transport;

import java.util.List;

import org.dw.reliablemessage.core.listener.ListenerRegistry;

/**
 * 消费传输层绑定器。
 * <p>
 * core 层只依赖这个 SPI 来拉起监听器，不再直接依赖具体 MQ 客户端。
 */
public interface MessageTransportConsumerBinder {

    /**
     * 为当前监听器注册表创建并绑定消费容器。
     *
     * @param registry          监听器注册表
     * @param batchListener     批量消息回调
     * @param rebalanceListener 再均衡监听器
     * @return 已创建的消费容器句柄
     */
    List<MessageTransportConsumerHandle> bind(ListenerRegistry registry,
                                              MessageTransportBatchListener batchListener,
                                              TransportConsumerRebalanceListener rebalanceListener);
}
