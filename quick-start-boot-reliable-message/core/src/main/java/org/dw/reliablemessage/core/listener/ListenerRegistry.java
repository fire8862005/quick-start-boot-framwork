package org.dw.reliablemessage.core.listener;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;

/**
 * 监听器注册表。
 */
public class ListenerRegistry {

    private final Map<String, RegisteredListener> listenersById;

    private final Map<String, RegisteredListener> listenersBySubscription;

    public ListenerRegistry(Collection<RegisteredListener> listeners) {
        Map<String, RegisteredListener> byId = new LinkedHashMap<>();
        Map<String, RegisteredListener> bySubscription = new LinkedHashMap<>();
        for (RegisteredListener listener : listeners) {
            String id = listener.definition().getId();
            if (id == null || id.isBlank()) {
                throw new ReliableMessageConfigurationException("监听器定义缺少 id");
            }
            RegisteredListener existingById = byId.putIfAbsent(id, listener);
            if (existingById != null && existingById != listener) {
                throw new ReliableMessageConfigurationException("检测到重复监听器 id: " + id);
            }
            String subscriptionKey = listener.definition().uniqueSubscriptionKey();
            RegisteredListener existingBySubscription = bySubscription.putIfAbsent(subscriptionKey, listener);
            if (existingBySubscription != null && existingBySubscription != listener) {
                throw new ReliableMessageConfigurationException("检测到重复的 topic/group 组合: " + subscriptionKey);
            }
        }
        this.listenersById = Map.copyOf(byId);
        this.listenersBySubscription = Map.copyOf(bySubscription);
    }

    public int size() {
        return listenersById.size();
    }

    public List<RegisteredListener> listeners() {
        return List.copyOf(listenersById.values());
    }

    public RegisteredListener getRequired(String id) {
        RegisteredListener listener = listenersById.get(id);
        if (listener == null) {
            throw new ReliableMessageConfigurationException("未找到监听器: " + id);
        }
        return listener;
    }

    public RegisteredListener getBySubscription(String topic, String group) {
        return listenersBySubscription.get(topic + "::" + group);
    }

}
