package org.dw.netty.sample.custom;

import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.dw.netty.sample.message.ExampleMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sample 自定义协议消息处理器。
 * <p>
 * 用于演示自定义协议接入后如何进入统一业务消息分发链。
 */
@Slf4j
@Component
@Profile("custom")
@RequiredArgsConstructor
public class SampleCustomMessageProcessor extends AbstractCommandProcessor<ExampleMessage> {

    private final SampleCustomProtocolRecorder sampleCustomProtocolRecorder;

    @Override
    protected void doHandle(ChannelHandlerContext ctx, ExampleMessage message) {
        // 这里不回包，只记录和打印，目的是演示“自定义协议也会走统一分发链”。
        sampleCustomProtocolRecorder.record(message);
        log.info("收到 custom 协议业务消息: content={}, priority={}", message.getContent(), message.getPriority());
    }

}
