package org.dw.netty.sample.service;

import org.springframework.stereotype.Service;

import io.netty.channel.ChannelHandlerContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 示例响应分发服务。
 * <p>
 * 负责将 Sample 业务层生成的响应投递方案转换为具体的 Netty 发送动作，
 * 让消息处理器只保留最薄的一层接入适配职责。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SampleReplyDispatchService {

    private final SampleSessionService sampleSessionService;

    /**
     * 按投递方案分发响应。
     */
    public void dispatch(ChannelHandlerContext ctx, SampleReplyPlan replyPlan) {
        if (replyPlan == null || replyPlan.getResponseMessage() == null) {
            log.debug("示例响应分发跳过：未生成可投递响应");
            return;
        }

        if (replyPlan.getRouteType() == SampleReplyPlan.RouteType.USERNAME_ALIAS && hasText(replyPlan.getTarget())) {
            sampleSessionService.sendMessageToUser(replyPlan.getTarget(), replyPlan.getResponseMessage());
            return;
        }
        if (replyPlan.getRouteType() == SampleReplyPlan.RouteType.CLIENT_ID_ALIAS && hasText(replyPlan.getTarget())) {
            sampleSessionService.sendMessageToClient(replyPlan.getTarget(), replyPlan.getResponseMessage());
            return;
        }

        ctx.writeAndFlush(replyPlan.getResponseMessage());
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
