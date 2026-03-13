package org.dw.netty.core.channel;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.protocol.ProtocolDefinition;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.transport.TransportChannelConfigurator;
import org.springframework.util.StringUtils;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import lombok.extern.slf4j.Slf4j;

/**
 * Netty 服务端通道初始化器。
 * <p>
 * 当前仅支持静态单协议装配：根据 `netty.protocol` 选择唯一协议定义并装配 pipeline。
 */
@Slf4j
public class NettyServerChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final ProtocolDefinitionRegistry protocolDefinitionRegistry;
    private final ProtocolRuntimeContext protocolRuntimeContext;
    private final NettyProperties nettyProperties;
    private final TransportChannelConfigurator transportChannelConfigurator;

    public NettyServerChannelInitializer(
            ProtocolDefinitionRegistry protocolDefinitionRegistry,
            ProtocolRuntimeContext protocolRuntimeContext,
            NettyProperties nettyProperties,
            TransportChannelConfigurator transportChannelConfigurator) {
        this.protocolDefinitionRegistry = protocolDefinitionRegistry;
        this.protocolRuntimeContext = protocolRuntimeContext;
        this.nettyProperties = nettyProperties;
        this.transportChannelConfigurator = transportChannelConfigurator;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        transportChannelConfigurator.configure(ch);
        configureProtocol(ch);
        log.debug("Channel initialized {}", ch.id().asShortText());
    }

    private void configureProtocol(SocketChannel ch) {
        String protocolName = resolveProtocolName();
        if (ProtocolNames.isReservedProtocol(protocolName)) {
            throw new IllegalStateException("Protocol is reserved only and has no runnable definition: " + protocolName);
        }

        ProtocolDefinition definition = protocolDefinitionRegistry.getDefinition(protocolName);
        if (definition == null) {
            throw new IllegalStateException("No protocol definition found: " + protocolName);
        }

        definition.configure(ch, protocolRuntimeContext);
        log.info("Static protocol configured protocol={}, channel={}", protocolName, ch.id().asShortText());
    }

    private String resolveProtocolName() {
        if (StringUtils.hasText(nettyProperties.getProtocol())) {
            return nettyProperties.getProtocol();
        }
        return ProtocolNames.STRING;
    }
}
