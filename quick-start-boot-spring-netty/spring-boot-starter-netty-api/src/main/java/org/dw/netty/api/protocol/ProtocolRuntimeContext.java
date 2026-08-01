package org.dw.netty.api.protocol;

import io.netty.channel.ChannelPipeline;

/**
 * 协议运行时上下文公开接口。
 * <p>
 * 自定义协议只能通过这些受控方法接入框架公共链路，不能直接依赖 core handler 类型。
 */
public interface ProtocolRuntimeContext {

    /**
     * 添加统一业务消息分发链路。
     */
    void addBusinessMessageDispatch(ChannelPipeline pipeline);

    /**
     * 添加全局异常处理器。
     */
    void addGlobalExceptionHandler(ChannelPipeline pipeline);

    /**
     * 添加出站异常处理器。
     */
    void addOutboundExceptionHandler(ChannelPipeline pipeline);

    /**
     * 添加协议出站后的公共出站链路。
     */
    void addOutboundInfrastructure(ChannelPipeline pipeline);

    /**
     * 返回公开协议消息映射注册表。
     */
    ProtocolMessageMapperRegistry protocolMessageMapperRegistry();

}
