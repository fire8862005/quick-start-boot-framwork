package org.dw.netty.core.protocol.defaults;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.core.protocol.AbstractProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolErrorContext;
import org.dw.netty.core.protocol.ProtocolErrorResponseSupport;
import org.dw.netty.core.protocol.ProtocolMessageExchangePattern;

/**
 * 默认 `string` 协议覆盖基类。
 * <p>
 * 仅用于覆盖框架默认 `string` 协议实现，协议名固定为 `string`，不能修改。
 */
public abstract class AbstractStringProtocolDefinition extends AbstractProtocolDefinition {

    protected AbstractStringProtocolDefinition() {
        super(ProtocolNames.STRING, ProtocolMessageExchangePattern.BUSINESS_MESSAGE, true);
    }

    @Override
    public Object buildErrorResponse(ProtocolErrorContext context) {
        return ProtocolErrorResponseSupport.buildStringFrame(context);
    }
}
