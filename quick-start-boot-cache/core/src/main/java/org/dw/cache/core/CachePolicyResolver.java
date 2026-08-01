package org.dw.cache.core;

import java.util.Map;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.model.CachePolicyDefinition;

/**
 * 缓存策略解析器。
 */
public class CachePolicyResolver {

    public static final String DEFAULT_POLICY_NAME = "default";

    private final Map<String, CachePolicyDefinition> policies;

    public CachePolicyResolver(Map<String, CachePolicyDefinition> policies) {
        this.policies = Map.copyOf(policies);
    }

    public CachePolicyDefinition resolve(String policyName) {
        String actualPolicyName = (policyName == null || policyName.isBlank()) ? DEFAULT_POLICY_NAME : policyName;
        CachePolicyDefinition policy = policies.get(actualPolicyName);
        if (policy == null) {
            throw new CacheConfigurationException("未找到缓存策略: " + actualPolicyName, null,
                    Map.of("policyName", actualPolicyName));
        }
        return policy;
    }

    public Map<String, CachePolicyDefinition> getPolicies() {
        return policies;
    }

}
