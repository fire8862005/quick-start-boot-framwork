package org.dw.netty.api.protocol;

/**
 * 协议元数据。
 *
 * @param protocolName 协议名称
 * @param messageExchangePattern 消息交换模式
 * @param businessMessageProtocol 是否进入统一业务消息分发链路
 */
public record ProtocolMetadata(
        String protocolName,
        ProtocolMessageExchangePattern messageExchangePattern,
        boolean businessMessageProtocol) {
}
