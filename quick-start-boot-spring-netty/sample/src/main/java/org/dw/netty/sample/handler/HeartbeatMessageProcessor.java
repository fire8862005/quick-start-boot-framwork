package org.dw.netty.sample.handler;

import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.dw.netty.sample.service.SampleHeartbeatApplicationService;
import org.dw.netty.sample.service.SampleReplyDispatchService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 心跳消息处理器。
 * <p>
 * 处理器仅负责读取当前连接标识并委派给 Sample 心跳业务服务， 不再直接编排客户端状态刷新和回包路由细节。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HeartbeatMessageProcessor extends AbstractCommandProcessor<HeartbeatMessage> {

    private final SampleHeartbeatApplicationService sampleHeartbeatApplicationService;

    private final SampleReplyDispatchService sampleReplyDispatchService;

    @Override
    protected void doHandle(MessageContext context, HeartbeatMessage message) {
        // 心跳处理依赖真实连接 ID，因此优先从 Netty 上下文读取当前连接标识。
        sampleReplyDispatchService
            .dispatch(context, sampleHeartbeatApplicationService.handleHeartbeat(message, context.connectionId()))
            .whenComplete((result, throwable) -> {
                if (throwable != null) {
                    log.error("示例心跳响应异步投递失败: connectionId={}", context.connectionId(), throwable);
                }
            });
    }

}
