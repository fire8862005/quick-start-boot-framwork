package org.dw.netty.api.protocol;

import org.dw.netty.core.protocol.support.ProtocolMessageMapperRegistry;

/**
 * 通用协议消息映射处理器公开包装。
 * <p>
 * 供自定义协议定义在 pipeline 中把原生入站对象映射为统一业务消息。
 */
public class ProtocolMessageMappingHandler extends org.dw.netty.core.handle.in.ProtocolMessageMappingHandler {

    public ProtocolMessageMappingHandler(String protocolName,
                                         String mapperKey,
                                         ProtocolMessageMapperRegistry protocolMessageMapperRegistry) {
        super(protocolName, mapperKey, protocolMessageMapperRegistry);
    }

    public ProtocolMessageMappingHandler(String protocolName,
                                         String mapperKey,
                                         ProtocolRuntimeContext protocolRuntimeContext) {
        this(protocolName, mapperKey, protocolRuntimeContext.protocolMessageMapperRegistry());
    }
}
