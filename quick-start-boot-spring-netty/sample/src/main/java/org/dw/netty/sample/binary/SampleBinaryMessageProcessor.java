package org.dw.netty.sample.binary;

import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.dw.netty.sample.message.ExampleMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sample binary 协议消息处理器。
 * <p>
 * 处理经 {@link SampleBinaryPayloadMapper} 转换后的统一业务消息，证明 binary 协议不会泄漏到业务处理层。
 */
@Slf4j
@Component
@Profile("binary")
@RequiredArgsConstructor
public class SampleBinaryMessageProcessor extends AbstractCommandProcessor<ExampleMessage> {

    private final SampleBinaryProtocolRecorder sampleBinaryProtocolRecorder;

    @Override
    protected void doHandle(ChannelHandlerContext ctx, ExampleMessage message) {
        sampleBinaryProtocolRecorder.record(message);
        log.info("收到 binary 协议业务消息: content={}, priority={}", message.getContent(), message.getPriority());
    }

}
