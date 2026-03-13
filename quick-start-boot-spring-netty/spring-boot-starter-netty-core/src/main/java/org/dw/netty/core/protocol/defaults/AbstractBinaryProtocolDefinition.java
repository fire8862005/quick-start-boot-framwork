package org.dw.netty.core.protocol.defaults;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.core.protocol.AbstractProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolErrorContext;
import org.dw.netty.core.protocol.ProtocolErrorResponseSupport;
import org.dw.netty.core.protocol.ProtocolMessageExchangePattern;

/**
 * 默认 `binary` 协议覆盖基类。
 * <p>
 * 仅用于覆盖框架默认 `binary` 协议实现，协议名固定为 `binary`，不能修改。
 */
public abstract class AbstractBinaryProtocolDefinition extends AbstractProtocolDefinition {

    protected AbstractBinaryProtocolDefinition() {
        super(ProtocolNames.BINARY, ProtocolMessageExchangePattern.BUSINESS_MESSAGE, true);
    }

    @Override
    public Object buildErrorResponse(ProtocolErrorContext context) {
        return ProtocolErrorResponseSupport.buildRawBinaryFrame(context);
    }
}
