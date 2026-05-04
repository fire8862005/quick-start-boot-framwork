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
     * 返回 reliable-message transport provider 身份。
     * <p>
     * 该身份用于框架级 provider 约束校验，不依赖底层 MQ 客户端 Bean，避免和业务自用 MQ
     * 基础设施产生耦合。
     *
     * @return provider 标识，如 {@code kafka}、{@code pulsar}、{@code rabbitmq}、{@code rocketmq}
     */
    String provider();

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
