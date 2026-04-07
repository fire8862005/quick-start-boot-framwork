package org.dw.ai.core.observer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.port.AgentEventListener;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.AgentEventSubscriptionRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 统一把事件派发给多个监听器。
 */
public class CompositeAgentObserver implements AgentObserver, AgentEventSubscriptionRegistry {

    private static final Logger log = LoggerFactory.getLogger(CompositeAgentObserver.class);

    private final List<AgentEventListener> listeners;

    private final CopyOnWriteArrayList<DynamicListener> dynamicListeners = new CopyOnWriteArrayList<>();

    public CompositeAgentObserver(List<AgentEventListener> listeners) {
        this.listeners = listeners;
    }

    @Override
    public void observe(AgentEvent event) {
        for (AgentEventListener listener : this.listeners) {
            try {
                listener.onEvent(event);
            }
            catch (Exception ex) {
                log.warn("忽略 Agent 事件监听异常，event={}, listener={}", event.name(), listener.getClass().getName(), ex);
            }
        }
        for (DynamicListener dynamicListener : this.dynamicListeners) {
            if (!dynamicListener.filter().test(event)) {
                continue;
            }
            try {
                dynamicListener.listener().onEvent(event);
            }
            catch (Exception ex) {
                log.warn("忽略动态 Agent 事件监听异常，event={}", event.name(), ex);
            }
        }
    }

    @Override
    public AutoCloseable registerListener(Predicate<AgentEvent> filter, AgentEventListener listener) {
        DynamicListener dynamicListener = new DynamicListener(filter, listener);
        this.dynamicListeners.add(dynamicListener);
        return () -> this.dynamicListeners.remove(dynamicListener);
    }

    private record DynamicListener(Predicate<AgentEvent> filter, AgentEventListener listener) {
    }

}
