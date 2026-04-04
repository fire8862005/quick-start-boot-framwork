package org.dw.ai.core.memory;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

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
            AgentMemoryPolicy annotation = provider.getClass().getAnnotation(AgentMemoryPolicy.class);
            if (annotation == null) {
                continue;
            }
            mappings.put(annotation.value(), provider);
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

}
