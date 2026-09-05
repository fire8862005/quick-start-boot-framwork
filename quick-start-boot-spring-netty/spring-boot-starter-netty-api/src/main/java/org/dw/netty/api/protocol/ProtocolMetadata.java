package org.dw.netty.api.protocol;

/**
 * 协议元数据。
 *
 * @param protocolName 协议名称
 * @param dispatchMode 协议完成解码后的分发方式
 */
public record ProtocolMetadata(String protocolName, ProtocolDispatchMode dispatchMode) {
}
