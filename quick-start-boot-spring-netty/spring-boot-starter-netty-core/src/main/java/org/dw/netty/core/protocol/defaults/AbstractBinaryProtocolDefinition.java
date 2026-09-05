package org.dw.netty.core.protocol.defaults;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.AbstractProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolErrorContext;
import org.dw.netty.core.protocol.ProtocolErrorResponseSupport;
import org.dw.netty.api.protocol.ProtocolDispatchMode;

/**
 * 默认 `binary` 协议覆盖基类。
 * <p>
 * 仅用于覆盖框架默认 `binary` 协议实现，协议名固定为 `binary`，不能修改。
 */
public abstract class AbstractBinaryProtocolDefinition extends AbstractProtocolDefinition {

    protected AbstractBinaryProtocolDefinition() {
        super(ProtocolNames.BINARY, ProtocolDispatchMode.BUSINESS_MESSAGE);
    }

    @Override
    public Object buildErrorResponse(ProtocolErrorContext context) {
        return ProtocolErrorResponseSupport.buildRawBinaryFrame(context);
    }

}
