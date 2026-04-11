package org.dw.ai.core.runtime;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AgentIdentityAllocatorTest {

    @Test
    void shouldAllocateChildIdentityFromParentScope() {
        AgentIdentityAllocator allocator = new AgentIdentityAllocator();

        AgentIdentityAllocator.AllocatedIdentity identity = allocator.allocateChild(
                "run-1",
                "agent:run-1:planner",
                "agent:run-1:root",
                "worker");

        assertThat(identity.agentId()).isEqualTo("agent:run-1:worker-1");
        assertThat(identity.parentAgentId()).isEqualTo("agent:run-1:planner");
        assertThat(identity.rootAgentId()).isEqualTo("agent:run-1:root");
    }

    @Test
    void shouldIncrementSequencePerRunAndRole() {
        AgentIdentityAllocator allocator = new AgentIdentityAllocator();

        AgentIdentityAllocator.AllocatedIdentity first = allocator.allocateChild(
                "run-1",
                "agent:run-1:planner",
                "agent:run-1:root",
                "worker");
        AgentIdentityAllocator.AllocatedIdentity second = allocator.allocateChild(
                "run-1",
                "agent:run-1:planner",
                "agent:run-1:root",
                "worker");

        assertThat(first.agentId()).isEqualTo("agent:run-1:worker-1");
        assertThat(second.agentId()).isEqualTo("agent:run-1:worker-2");
    }

    @Test
    void shouldTreatLiteralNullTextAsMissingIdentityInput() {
        AgentIdentityAllocator allocator = new AgentIdentityAllocator();

        AgentIdentityAllocator.AllocatedIdentity identity = allocator.allocateChild(
                "run-1",
                "null",
                "null",
                null);

        assertThat(identity.agentId()).isEqualTo("agent:run-1:child-1");
        assertThat(identity.parentAgentId()).isNull();
        assertThat(identity.rootAgentId()).isNull();
    }
}
