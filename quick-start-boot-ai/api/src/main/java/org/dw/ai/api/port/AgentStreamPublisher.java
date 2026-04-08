package org.dw.ai.api.port;

import org.dw.ai.api.model.AgentStreamEvent;

/**
 * Agent 流事件发布接口，用于将事件推送到流总线。
 */
public interface AgentStreamPublisher {

    void publish(AgentStreamEvent event);

}
