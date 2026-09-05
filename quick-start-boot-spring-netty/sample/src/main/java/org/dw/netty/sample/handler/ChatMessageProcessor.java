package org.dw.netty.sample.handler;

import org.dw.netty.api.processor.AbstractCommandProcessor;
import org.dw.netty.sample.message.ChatMessage;
import org.dw.netty.sample.service.SampleChatApplicationService;
import org.dw.netty.sample.service.SampleReplyDispatchService;
import org.springframework.stereotype.Component;

import org.dw.netty.api.context.MessageContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 聊天消息处理器。
 * <p>
 * 处理器仅负责接入层委派和响应分发， Sample 聊天的校验、分流和确认响应均下沉到业务服务层。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatMessageProcessor extends AbstractCommandProcessor<ChatMessage> {

    private final SampleChatApplicationService sampleChatApplicationService;

    private final SampleReplyDispatchService sampleReplyDispatchService;

    @Override
    protected void doHandle(MessageContext context, ChatMessage message) {
        // 处理器本身不拼业务响应，只负责把命令交给应用服务再按计划分发结果。
        sampleChatApplicationService.handleInboundMessage(message)
            .thenCompose(replyPlan -> sampleReplyDispatchService.dispatch(context, replyPlan))
            .whenComplete((result, throwable) -> {
                if (throwable != null) {
                    log.error("示例聊天响应异步投递失败: connectionId={}", context.connectionId(), throwable);
                }
            });
    }

}
