package org.dw.netty.core.protocol;

/**
 * 协议元数据。
 * <p>
 * 统一描述协议名称、消息交换模式以及该协议是否进入统一业务消息模型。
 */
public record ProtocolMetadata(
        String protocolName,
        ProtocolMessageExchangePattern messageExchangePattern,
        boolean businessMessageProtocol) {
}
