package org.dw.ai.core.stream;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.port.AgentStreamListener;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 简单的内存事件总线，适用于单机流式场景。
 * 以订阅器列表驱动事件分发，避免额外的异步线程池复杂度。
 */
public class InMemoryAgentStreamBus implements AgentStreamPublisher, AgentStreamSubscriptionRegistry {

    private static final Logger LOGGER = LoggerFactory.getLogger(InMemoryAgentStreamBus.class);

    private record Subscription(Predicate<AgentStreamEvent> filter, AgentStreamListener listener) {
    }

    private final List<Subscription> subscriptions = new CopyOnWriteArrayList<>();

    /**
     * 按注册顺序同步分发事件，任何监听器抛出的异常不会影响其他订阅者。
     */
    @Override
    public void publish(AgentStreamEvent event) {
        for (Subscription subscription : this.subscriptions) {
            boolean matches;
            try {
                matches = subscription.filter().test(event);
            } catch (RuntimeException ex) {
                LOGGER.warn("事件筛选器异常，跳过该订阅: eventId={}, filter={}", event.eventId(), subscription.filter(), ex);
                continue;
            }
            if (!matches) {
                continue;
            }
            try {
                subscription.listener().onEvent(event);
            } catch (RuntimeException ex) {
                LOGGER.warn("事件监听器异常，继续分发: eventId={}, listener={}", event.eventId(), subscription.listener(), ex);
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
