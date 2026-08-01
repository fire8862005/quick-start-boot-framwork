package org.dw.netty.sample.handler;

import org.dw.netty.api.context.NettyConnectionContext;
import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.dw.netty.sample.message.HeartbeatMessage;
import org.dw.netty.sample.service.SampleHeartbeatApplicationService;
import org.dw.netty.sample.service.SampleReplyDispatchService;
import org.springframework.stereotype.Component;

import io.netty.channel.ChannelHandlerContext;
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
    protected void doHandle(ChannelHandlerContext ctx, HeartbeatMessage message) {
        String connectionId = NettyConnectionContext.currentConnectionId(ctx);
        // 心跳处理依赖真实连接 ID，因此优先从 Netty 上下文读取当前连接标识。
        sampleReplyDispatchService.dispatch(ctx,
                sampleHeartbeatApplicationService.handleHeartbeat(message, connectionId));
    }

}
