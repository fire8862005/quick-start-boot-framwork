package org.dw.ai.api.port;

import org.dw.ai.api.model.AgentStreamEvent;

/**
 * 仅对单个 Agent 流事件感兴趣的监听器接口。
 */
@FunctionalInterface
public interface AgentStreamListener {

    void onEvent(AgentStreamEvent event);

}
