package org.dw.netty.core.channel;

import org.dw.netty.common.constant.ProtocolNames;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.core.protocol.ProtocolConfiguratorRegistry;
import org.dw.netty.core.protocol.ProtocolDetectionHandlerFactory;
import org.dw.netty.core.protocol.ProtocolPipelineConfigurator;
import org.dw.netty.core.transport.TransportChannelConfigurator;
import org.springframework.util.StringUtils;

import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class NettyServerChannelInitializer extends ChannelInitializer<SocketChannel> {

    private final ProtocolDetectionHandlerFactory protocolDetectionHandlerFactory;
    private final ProtocolConfiguratorRegistry protocolConfiguratorRegistry;
    private final NettyProperties nettyProperties;
    private final TransportChannelConfigurator transportChannelConfigurator;

    public NettyServerChannelInitializer(
            ProtocolDetectionHandlerFactory protocolDetectionHandlerFactory,
            ProtocolConfiguratorRegistry protocolConfiguratorRegistry,
            NettyProperties nettyProperties,
            TransportChannelConfigurator transportChannelConfigurator) {
        this.protocolDetectionHandlerFactory = protocolDetectionHandlerFactory;
        this.protocolConfiguratorRegistry = protocolConfiguratorRegistry;
        this.nettyProperties = nettyProperties;
        this.transportChannelConfigurator = transportChannelConfigurator;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        transportChannelConfigurator.configure(ch);
        addProtocolHandlers(ch);
        log.debug("Channel initialized {}", ch.id().asShortText());
    }

    private void addProtocolHandlers(SocketChannel ch) {
        boolean selectorEnabled = nettyProperties.getSelector() != null && nettyProperties.getSelector().isEnabled();
        if (selectorEnabled && protocolDetectionHandlerFactory != null) {
            ch.pipeline().addLast("protocolDetection", protocolDetectionHandlerFactory.createHandler());
            return;
        }

        if (selectorEnabled) {
            log.warn("Protocol selector is enabled but no detection handler is available, fallback to static protocol {}",
                    resolveProtocolName());
        }

        configureStaticProtocol(ch);
    }

    private void configureStaticProtocol(SocketChannel ch) {
        String protocolName = resolveProtocolName();
        if (ProtocolNames.isReservedProtocol(protocolName)) {
            throw new IllegalStateException("Protocol is reserved only and has no runnable configurator: " + protocolName);
        }

        ProtocolPipelineConfigurator configurator = protocolConfiguratorRegistry.getConfigurator(protocolName);
        if (configurator == null) {
            throw new IllegalStateException("No protocol configurator found: " + protocolName);
        }

        configurator.configure(ch);
        log.info("Static protocol configured protocol={}, channel={}", protocolName, ch.id().asShortText());
    }

    private String resolveProtocolName() {
        if (StringUtils.hasText(nettyProperties.getProtocol())) {
            return nettyProperties.getProtocol();
        }
        return ProtocolNames.STRING_V1;
    }
}
