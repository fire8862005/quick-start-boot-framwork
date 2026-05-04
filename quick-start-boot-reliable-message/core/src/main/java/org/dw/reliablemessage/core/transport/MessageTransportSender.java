package org.dw.reliablemessage.core.transport;

import java.util.concurrent.CompletableFuture;

import org.dw.reliablemessage.api.model.ReliableMessage;

/**
 * 消息传输发送端口。
 */
public interface MessageTransportSender {

    /**
     * 返回 reliable-message transport provider 身份。
     * <p>
     * 自动装配只基于这个 SPI 身份做 provider 冲突校验，避免把应用中无关的 MQ 基础设施 Bean
     * 误判为 reliable-message 已接入的 provider。
     *
     * @return provider 标识，如 {@code kafka}、{@code pulsar}、{@code rabbitmq}、{@code rocketmq}
     */
    String provider();

    /**
     * 发送消息到具体传输层。
     *
     * @param message 可靠消息
     * @return 传输层结果
     */
    CompletableFuture<TransportSendResult> send(ReliableMessage<?> message);
}
