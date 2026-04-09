package org.dw.ai.core.runtime;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentState;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证共享身份解析 helper 的兜底规则，避免不同发布点再次漂移。
 */
class AgentStreamIdentityResolverTest {

    @Test
    void shouldFallbackToRootAgentWhenIdentityMissing() {
        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", "hello");

        AgentStreamIdentityResolver.AgentIdentity identity = AgentStreamIdentityResolver.resolve(state);

        assertThat(identity.agentId()).isEqualTo("agent:run-1:root");
        assertThat(identity.parentAgentId()).isNull();
        assertThat(identity.rootAgentId()).isEqualTo("agent:run-1:root");
    }

    @Test
    void shouldPreserveExplicitParentAndRootWhenAgentIdMissing() {
        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", "hello");
        state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, "parent-1");
        state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "root-1");

        AgentStreamIdentityResolver.AgentIdentity identity = AgentStreamIdentityResolver.resolve(state);

        assertThat(identity.agentId()).isEqualTo("agent:run-1:root");
        assertThat(identity.parentAgentId()).isEqualTo("parent-1");
        assertThat(identity.rootAgentId()).isEqualTo("root-1");
    }

    @Test
    void shouldTreatLiteralNullAsMissing() {
        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", "hello");
        state.putAttribute(AgentStateAttributeKeys.AGENT_ID, " null ");
        state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, " NULL ");
        state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "null");

        AgentStreamIdentityResolver.AgentIdentity identity = AgentStreamIdentityResolver.resolve(state);

        assertThat(identity.agentId()).isEqualTo("agent:run-1:root");
        assertThat(identity.parentAgentId()).isNull();
        assertThat(identity.rootAgentId()).isEqualTo("agent:run-1:root");
    }
}
