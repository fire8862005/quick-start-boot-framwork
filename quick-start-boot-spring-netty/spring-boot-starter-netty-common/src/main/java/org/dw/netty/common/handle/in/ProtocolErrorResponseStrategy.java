package org.dw.netty.common.handle.in;

public interface ProtocolErrorResponseStrategy {

    boolean supports(String protocolType);

    Object build(ProtocolErrorResponseContext context);

    default boolean shouldCloseAfterWrite() {
        return false;
    }
}
