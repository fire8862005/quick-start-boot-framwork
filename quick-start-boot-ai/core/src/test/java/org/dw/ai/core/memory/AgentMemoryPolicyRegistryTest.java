package org.dw.ai.core.memory;

import java.util.List;

import org.dw.ai.api.annotation.AgentMemoryPolicy;
import org.dw.ai.api.model.AgentMemoryCandidate;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.AgentMemoryPolicyProvider;
import org.dw.ai.api.port.ModelGateway;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 长期记忆策略注册表测试。
 */
class AgentMemoryPolicyRegistryTest {

    @Test
    void shouldResolvePolicyAnnotationFromSubclassProxy() {
        ProxyPrimaryPolicy provider = new ProxyPrimaryPolicy();

        AgentMemoryPolicyRegistry registry = new AgentMemoryPolicyRegistry(List.of(provider));

        assertThat(registry.getByName("primary")).isSameAs(provider);
    }

    @Test
    void shouldRejectDuplicatePolicyNames() {
        assertThatThrownBy(() -> new AgentMemoryPolicyRegistry(List.of(new PrimaryPolicy(), new AnotherPrimaryPolicy())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("检测到重复记忆策略名");
    }

    @AgentMemoryPolicy("primary")
    static class PrimaryPolicy implements AgentMemoryPolicyProvider {

        @Override
        public List<AgentMemoryCandidate> extract(AgentState state, ModelGateway modelGateway) {
            return List.of();
        }
    }

    static class ProxyPrimaryPolicy extends PrimaryPolicy {
    }

    @AgentMemoryPolicy("primary")
    static class AnotherPrimaryPolicy implements AgentMemoryPolicyProvider {

        @Override
        public List<AgentMemoryCandidate> extract(AgentState state, ModelGateway modelGateway) {
            return List.of();
        }
    }

}
