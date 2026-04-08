package org.dw.ai.api.port;

import java.util.function.Predicate;

import org.dw.ai.api.model.AgentStreamEvent;

/**
 * 为订阅者提供筛选器注册的入口，按条件接收符合的事件流。
 */
public interface AgentStreamSubscriptionRegistry {

    AutoCloseable registerListener(Predicate<AgentStreamEvent> filter, AgentStreamListener listener);

}
