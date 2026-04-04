package org.dw.ai.api.port;

import org.dw.ai.api.model.AgentEvent;

/**
 * Agent 事件监听器。
 */
@FunctionalInterface
public interface AgentEventListener {

    /**
     * 处理一条运行时事件。
     *
     * @param event 运行时事件
     */
    void onEvent(AgentEvent event);

}
