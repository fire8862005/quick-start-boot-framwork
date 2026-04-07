package org.dw.ai.core.memory;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.dw.ai.api.annotation.AgentMemoryPolicy;
import org.dw.ai.api.port.AgentMemoryPolicyProvider;

/**
 * 长期记忆策略注册表。
 */
public class AgentMemoryPolicyRegistry {

    private final Map<String, AgentMemoryPolicyProvider> providersByName;

    public AgentMemoryPolicyRegistry(Collection<AgentMemoryPolicyProvider> providers) {
        Map<String, AgentMemoryPolicyProvider> mappings = new LinkedHashMap<>();
        for (AgentMemoryPolicyProvider provider : providers) {
            AgentMemoryPolicy annotation = resolveAnnotation(provider.getClass());
            if (annotation == null) {
                continue;
            }
            AgentMemoryPolicyProvider previous = mappings.putIfAbsent(annotation.value(), provider);
            if (previous != null) {
                throw new IllegalStateException("检测到重复记忆策略名: " + annotation.value()
                        + "，来源=" + previous.getClass().getName() + " / " + provider.getClass().getName());
            }
        }
        this.providersByName = Map.copyOf(mappings);
    }

    public AgentMemoryPolicyProvider getDefault() {
        if (this.providersByName.isEmpty()) {
            return null;
        }
        return this.providersByName.values().iterator().next();
    }

    public AgentMemoryPolicyProvider getByName(String name) {
        if (name == null || name.isBlank()) {
            return getDefault();
        }
        return this.providersByName.get(name);
    }

    private AgentMemoryPolicy resolveAnnotation(Class<?> providerType) {
        for (Class<?> candidateType : candidateTypes(providerType)) {
            AgentMemoryPolicy annotation = candidateType.getAnnotation(AgentMemoryPolicy.class);
            if (annotation != null) {
                return annotation;
            }
        }
        return null;
    }

    private List<Class<?>> candidateTypes(Class<?> providerType) {
        Set<Class<?>> orderedTypes = new LinkedHashSet<>();
        collectClassHierarchy(providerType, orderedTypes);
        for (Class<?> interfaceType : providerType.getInterfaces()) {
            collectInterfaceHierarchy(interfaceType, orderedTypes);
        }
        return List.copyOf(orderedTypes);
    }

    private void collectClassHierarchy(Class<?> providerType, Set<Class<?>> orderedTypes) {
        Class<?> current = providerType;
        while (current != null && current != Object.class) {
            orderedTypes.add(current);
            for (Class<?> interfaceType : current.getInterfaces()) {
                collectInterfaceHierarchy(interfaceType, orderedTypes);
            }
            current = current.getSuperclass();
        }
    }

    private void collectInterfaceHierarchy(Class<?> interfaceType, Set<Class<?>> orderedTypes) {
        if (interfaceType == null || !orderedTypes.add(interfaceType)) {
            return;
        }
        for (Class<?> superInterface : interfaceType.getInterfaces()) {
            collectInterfaceHierarchy(superInterface, orderedTypes);
        }
    }

}
