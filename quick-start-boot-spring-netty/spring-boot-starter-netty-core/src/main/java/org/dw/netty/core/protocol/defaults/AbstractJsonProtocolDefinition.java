package org.dw.netty.core.protocol.defaults;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.api.protocol.AbstractProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolErrorContext;
import org.dw.netty.core.protocol.ProtocolErrorResponseSupport;
import org.dw.netty.api.protocol.ProtocolDispatchMode;

/**
 * 默认 `json` 协议覆盖基类。
 * <p>
 * 仅用于覆盖框架默认 `json` 协议实现，协议名固定为 `json`，不能修改。
 */
public abstract class AbstractJsonProtocolDefinition extends AbstractProtocolDefinition {

    protected AbstractJsonProtocolDefinition() {
        super(ProtocolNames.JSON, ProtocolDispatchMode.BUSINESS_MESSAGE);
    }

    @Override
    public Object buildErrorResponse(ProtocolErrorContext context) {
        return ProtocolErrorResponseSupport.buildJsonFrame(context);
    }

}
