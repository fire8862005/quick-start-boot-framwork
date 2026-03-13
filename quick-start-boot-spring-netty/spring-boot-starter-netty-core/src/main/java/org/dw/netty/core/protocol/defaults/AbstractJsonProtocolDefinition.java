package org.dw.netty.core.protocol.defaults;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.core.protocol.AbstractProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolErrorContext;
import org.dw.netty.core.protocol.ProtocolErrorResponseSupport;
import org.dw.netty.core.protocol.ProtocolMessageExchangePattern;

/**
 * 默认 `json` 协议覆盖基类。
 * <p>
 * 仅用于覆盖框架默认 `json` 协议实现，协议名固定为 `json`，不能修改。
 */
public abstract class AbstractJsonProtocolDefinition extends AbstractProtocolDefinition {

    protected AbstractJsonProtocolDefinition() {
        super(ProtocolNames.JSON, ProtocolMessageExchangePattern.BUSINESS_MESSAGE, true);
    }

    @Override
    public Object buildErrorResponse(ProtocolErrorContext context) {
        return ProtocolErrorResponseSupport.buildJsonFrame(context);
    }
}
