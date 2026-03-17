package org.dw.netty.api.protocol;

/**
 * 协议定义公开 SPI。
 * <p>
 * 业务侧如需扩展或覆盖协议，应优先依赖这个 API 包，而不是直接依赖 core 内部类型。
 */
public interface ProtocolDefinition extends org.dw.netty.core.protocol.ProtocolDefinition {
}
