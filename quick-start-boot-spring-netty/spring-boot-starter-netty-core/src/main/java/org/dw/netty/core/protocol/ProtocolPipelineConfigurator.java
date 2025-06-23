package org.dw.netty.core.protocol;

import io.netty.channel.socket.SocketChannel;

/**
 * 协议管道配置器接口
 * <p>
 * 定义了如何为一个特定的协议配置 Netty Channel Pipeline。
 * 每个具体的协议（如 JSON、Protobuf、自定义二进制协议等）都应该有自己的实现类。
 *
 * @author praying
 * @date 2024/03/19
 */
public interface ProtocolPipelineConfigurator {

    /**
     * 获取此配置器支持的协议名称。
     *
     * @return 协议的唯一名称，例如 "JSON_V1", "PROTOBUF_V2"
     */
    String getProtocolName();

    /**
     * 为指定的 Channel 配置专属的 Pipeline。
     * <p>
     * 这个方法会在协议被确定后调用，负责向 Pipeline 中添加所有必要的 ChannelHandler，
     * 包括帧解码器（如 LengthFieldBasedFrameDecoder）、消息编解码器、业务逻辑处理器等。
     *
     * @param ch 需要配置的 Channel
     */
    void configure(SocketChannel ch);
} 