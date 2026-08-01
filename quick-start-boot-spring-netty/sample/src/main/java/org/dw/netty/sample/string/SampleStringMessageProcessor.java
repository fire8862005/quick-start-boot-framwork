package org.dw.netty.sample.string;

import org.dw.netty.api.message.StringMessage;
import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sample string 协议消息处理器。
 * <p>
 * 内置 string 协议会把换行文本帧转换为 {@link StringMessage}，该处理器用于演示业务侧直接处理公开消息类型。
 */
@Slf4j
@Component
@Profile("string")
@RequiredArgsConstructor
public class SampleStringMessageProcessor extends AbstractCommandProcessor<StringMessage> {

    private final SampleStringProtocolRecorder sampleStringProtocolRecorder;

    @Override
    protected void doHandle(ChannelHandlerContext ctx, StringMessage message) {
        sampleStringProtocolRecorder.record(message);
        log.info("收到 string 协议业务消息: content={}", message.getContent());
    }

}
