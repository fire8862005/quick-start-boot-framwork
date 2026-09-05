package org.dw.netty.core.channel;

import org.dw.netty.api.protocol.ProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.ActiveProtocolDefinition;
import org.dw.netty.core.transport.TransportChannelConfigurator;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty 服务端通道初始化器。
 * <p>
 * 当前仅支持静态单协议装配：根据 `netty.protocol.name` 选择唯一协议定义并装配 pipeline。
 */
@Slf4j
public class NettyServerChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final ActiveProtocolDefinition activeProtocol;

    private final ProtocolRuntimeContext protocolRuntimeContext;

    private final TransportChannelConfigurator transportChannelConfigurator;

    public NettyServerChannelInitializer(ActiveProtocolDefinition activeProtocol,
            ProtocolRuntimeContext protocolRuntimeContext, TransportChannelConfigurator transportChannelConfigurator) {
        this.activeProtocol = activeProtocol;
        this.protocolRuntimeContext = protocolRuntimeContext;
        this.transportChannelConfigurator = transportChannelConfigurator;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        // pipeline 始终先装“传输公共段”，再装“协议专属段”。
        transportChannelConfigurator.configure(ch);
        configureProtocol(ch);
        log.debug("Channel initialized {}", ch.id().asShortText());
    }

    private void configureProtocol(SocketChannel ch) {
        String protocolName = activeProtocol.protocolName();
        ProtocolDefinition definition = activeProtocol.definition();
        definition.configure(ch, protocolRuntimeContext);
        // 走到这里说明该连接已经具备完整的协议编解码与分发链路。
        log.info("Static protocol configured protocol={}, channel={}", protocolName, ch.id().asShortText());
    }

}
