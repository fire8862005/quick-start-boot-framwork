package org.dw.ai.api.port;

import org.dw.ai.api.model.AgentEvent;

/**
 * Agent 运行时事件观察接口。
 */
@FunctionalInterface
public interface AgentObserver {

    /**
     * 发布一条运行时事件。
     *
     * @param event 运行时事件
     */
    void observe(AgentEvent event);

}
