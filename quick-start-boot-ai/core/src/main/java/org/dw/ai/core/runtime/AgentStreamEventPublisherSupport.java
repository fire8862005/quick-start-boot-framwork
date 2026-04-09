package org.dw.ai.core.runtime;

import java.time.LocalDateTime;

import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.core.support.AgentIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Agent 流事件发布辅助类。
 *
 * <p>
 * 当前多个运行时入口都需要做同一件事：
 * 1. 基于 {@link AgentState} 解析 5 字段身份模型
 * 2. 构造统一的 {@link AgentStreamEvent}
 * 3. 把“事件发布失败不打断主流程”作为统一边界
 *
 * <p>
 * 这里收成共享 helper，避免 ToolLoop / Gateway / ChildExecutor 各自维护一套发布细节。
 */
public final class AgentStreamEventPublisherSupport {

    private static final Logger log = LoggerFactory.getLogger(AgentStreamEventPublisherSupport.class);

    private AgentStreamEventPublisherSupport() {
    }

    public static void publish(AgentStreamPublisher publisher,
                               AgentState state,
                               String streamId,
                               String messageId,
                               String correlationId,
                               long sequence,
                               AgentStreamEventType eventType,
                               AgentStreamPayloadType payloadType,
                               Object payload) {
        if (state == null) {
            return;
        }
        AgentStreamIdentityResolver.AgentIdentity identity = AgentStreamIdentityResolver.resolve(state);
        safePublish(publisher, new AgentStreamEvent(
                AgentIds.newId(),
                state.getRunId(),
                state.getWorkflowId(),
                identity.agentId(),
                identity.parentAgentId(),
                identity.rootAgentId(),
                state.getCurrentNodeId(),
                streamId,
                messageId,
                sequence,
                eventType,
                payloadType,
                payload,
                LocalDateTime.now()));
    }

    /**
     * 发布边界：事件发布失败不允许中断主流程，但要留可观测日志。
     */
    public static void safePublish(AgentStreamPublisher publisher, AgentStreamEvent event) {
        if (publisher == null || event == null) {
            return;
        }
        try {
            publisher.publish(event);
        }
        catch (Throwable throwable) {
            log.warn("Agent 流事件发布失败，已忽略以保证主流程不中断: eventType={}, runId={}, workflowId={}, nodeId={}",
                    event.eventType(), event.runId(), event.workflowId(), event.nodeId(), throwable);
        }
    }
}
