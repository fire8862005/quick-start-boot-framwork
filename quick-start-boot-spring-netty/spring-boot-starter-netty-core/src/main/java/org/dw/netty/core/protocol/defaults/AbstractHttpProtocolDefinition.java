package org.dw.netty.core.protocol.defaults;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.core.protocol.AbstractProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolErrorContext;
import org.dw.netty.core.protocol.ProtocolErrorResponseSupport;
import org.dw.netty.core.protocol.ProtocolMessageExchangePattern;

/**
 * 默认 `http` 协议覆盖基类。
 * <p>
 * 仅用于覆盖框架默认 `http` 协议实现，协议名固定为 `http`，不能修改。
 */
public abstract class AbstractHttpProtocolDefinition extends AbstractProtocolDefinition {

    protected AbstractHttpProtocolDefinition() {
        super(ProtocolNames.HTTP, ProtocolMessageExchangePattern.NATIVE, false);
    }

    @Override
    public Object buildErrorResponse(ProtocolErrorContext context) {
        return ProtocolErrorResponseSupport.buildHttpResponse(context);
    }

    @Override
    public boolean shouldCloseAfterErrorWrite() {
        return true;
    }
}
