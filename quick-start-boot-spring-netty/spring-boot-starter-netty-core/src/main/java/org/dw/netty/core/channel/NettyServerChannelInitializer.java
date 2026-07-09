package org.dw.netty.core.channel;

import org.dw.netty.api.constant.ProtocolNames;
import org.dw.netty.common.support.NettyProperties;
import org.dw.netty.api.protocol.ProtocolDefinition;
import org.dw.netty.api.protocol.ProtocolRuntimeContext;
import org.dw.netty.core.protocol.ProtocolDefinitionRegistry;
import org.dw.netty.core.transport.TransportChannelConfigurator;
import org.springframework.util.StringUtils;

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
        // pipeline 始终先装“传输公共段”，再装“协议专属段”。
        transportChannelConfigurator.configure(ch);
        configureProtocol(ch);
        log.debug("Channel initialized {}", ch.id().asShortText());
    }

    private void configureProtocol(SocketChannel ch) {
        String protocolName = resolveProtocolName();
        if (ProtocolNames.isReservedProtocol(protocolName)) {
            // 预留协议名只允许作为占位，不允许直接运行。
            throw new IllegalStateException("Protocol is reserved only and has no runnable definition: " + protocolName);
        }

        ProtocolDefinition definition = protocolDefinitionRegistry.getDefinition(protocolName);
        if (definition == null) {
            throw new IllegalStateException("No protocol definition found: " + protocolName);
        }

        definition.configure(ch, protocolRuntimeContext);
        // 走到这里说明该连接已经具备完整的协议编解码与分发链路。
        log.info("Static protocol configured protocol={}, channel={}", protocolName, ch.id().asShortText());
    }

    private String resolveProtocolName() {
        if (StringUtils.hasText(nettyProperties.getProtocol().getName())) {
            return nettyProperties.getProtocol().getName();
        }
        return ProtocolNames.STRING;
    }
}
