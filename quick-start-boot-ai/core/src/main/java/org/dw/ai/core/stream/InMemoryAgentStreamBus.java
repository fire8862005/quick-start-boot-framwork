package org.dw.ai.core.stream;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.port.AgentStreamListener;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;

/**
 * 简单的内存事件总线，适用于单机流式场景。
 * 以订阅器列表驱动事件分发，避免额外的异步线程池复杂度。
 */
public class InMemoryAgentStreamBus implements AgentStreamPublisher, AgentStreamSubscriptionRegistry {

    private record Subscription(Predicate<AgentStreamEvent> filter, AgentStreamListener listener) {
    }

    private final List<Subscription> subscriptions = new CopyOnWriteArrayList<>();

    /**
     * 按注册顺序同步分发事件，保证回调顺序与流序号一致。
     */
    @Override
    public void publish(AgentStreamEvent event) {
        for (Subscription subscription : this.subscriptions) {
            if (subscription.filter().test(event)) {
                subscription.listener().onEvent(event);
            }
        }
    }

    /**
     * 提供带筛选器的监听器注册，并返回可关闭的订阅句柄。
     */
    @Override
    public AutoCloseable registerListener(Predicate<AgentStreamEvent> filter, AgentStreamListener listener) {
        Subscription subscription = new Subscription(filter, listener);
        this.subscriptions.add(subscription);
        return () -> this.subscriptions.remove(subscription);
    }
}
