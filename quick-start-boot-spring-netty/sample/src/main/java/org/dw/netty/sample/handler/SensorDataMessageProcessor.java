package org.dw.netty.sample.handler;

import org.dw.netty.core.message.AbstractCommandProcessor;
import org.dw.netty.sample.message.SensorDataMessage;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * 聊天消息处理器
 * <p>
 * 使用CommandHandler模式处理聊天消息，不自动回复。
 * 消息根据类型分别进行处理：
 * - 私聊消息：发送给目标用户
 * - 群聊消息：广播给所有在线用户
 * <p>
 * 虽然这是CommandHandler，但处理完成后会手动发送确认响应。
 * 
 * @author praying
 * @date 2024/3/18 23:45
 */
@Slf4j
@Component
public class SensorDataMessageProcessor extends AbstractCommandProcessor<SensorDataMessage> {

    @Override
    protected void doHandle(ChannelHandlerContext ctx, SensorDataMessage message) {
        log.info("处理SensorData消息: {}", message);
    }
} 