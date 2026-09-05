package org.dw.netty.sample.service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.springframework.stereotype.Service;

import org.dw.netty.api.context.MessageContext;
import org.dw.netty.api.message.SendResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 示例响应分发服务。
 * <p>
 * 负责将 Sample 业务层生成的响应投递方案转换为具体的 Netty 发送动作， 让消息处理器只保留最薄的一层接入适配职责。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SampleReplyDispatchService {

    private final SampleSessionService sampleSessionService;

    /**
     * 按投递方案分发响应。
     */
    public CompletionStage<SendResult> dispatch(MessageContext context, SampleReplyPlan replyPlan) {
        if (replyPlan == null || replyPlan.getResponseMessage() == null) {
            log.debug("示例响应分发跳过：未生成可投递响应");
            return CompletableFuture.completedFuture(null);
        }

        if (replyPlan.getRouteType() == SampleReplyPlan.RouteType.USERNAME_ALIAS && hasText(replyPlan.getTarget())) {
            // 通过用户名别名投递，适合“面向用户”的业务场景。
            return sampleSessionService.sendMessageToUser(replyPlan.getTarget(), replyPlan.getResponseMessage());
        }
        if (replyPlan.getRouteType() == SampleReplyPlan.RouteType.CLIENT_ID_ALIAS && hasText(replyPlan.getTarget())) {
            // 通过客户端别名投递，适合“一个用户多端”的更细粒度场景。
            return sampleSessionService.sendMessageToClient(replyPlan.getTarget(), replyPlan.getResponseMessage());
        }

        // 没有显式目标时，默认回当前连接，适合 request-response 场景。
        return context.reply(replyPlan.getResponseMessage());
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

}
