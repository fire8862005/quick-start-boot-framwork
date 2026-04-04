package org.dw.ai.core.observer;

import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.port.AgentObserver;

/**
 * 默认空实现，避免业务或框架内部到处写空判断。
 */
public class NoopAgentObserver implements AgentObserver {

    @Override
    public void observe(AgentEvent event) {
        // 默认不做任何事情。
    }

}
