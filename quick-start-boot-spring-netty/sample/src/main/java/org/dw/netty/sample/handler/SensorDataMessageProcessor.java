package org.dw.netty.sample.handler;

import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.dw.netty.sample.message.SensorDataMessage;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.extern.slf4j.Slf4j;

/**
 * 传感器数据消息处理器。
 * <p>
 * 当前作为 Sample 中的设备遥测示例，只记录收到的传感器数据，
 * 不承担聊天消息分发或自动回复逻辑。
 */
@Slf4j
@Component
public class SensorDataMessageProcessor extends AbstractCommandProcessor<SensorDataMessage> {

    @Override
    protected void doHandle(ChannelHandlerContext ctx, SensorDataMessage message) {
        // 当前 Sample 只把传感器数据当作“设备遥测示例”，因此这里仅做日志观测。
        log.info("处理传感器数据消息: {}", message);
    }
}
