package org.dw.netty.api.protocol;

import org.dw.netty.common.message.Message;

/**
 * 协议消息映射公开 SPI。
 * <p>
 * 用于把协议原生对象映射为统一业务消息。
 */
public interface ProtocolMessageMapper<R, S extends Message>
        extends org.dw.netty.core.protocol.support.ProtocolMessageMapper<R, S> {
}
