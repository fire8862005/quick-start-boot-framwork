package org.dw.netty.core.protocol;

import io.netty.channel.socket.SocketChannel;

public interface ProtocolPipelineConfigurator {

    String getProtocolName();

    default ProtocolMessageExchangePattern getMessageExchangePattern() {
        return ProtocolMessageExchangePattern.BUSINESS_MESSAGE;
    }

    void configure(SocketChannel ch);
}
