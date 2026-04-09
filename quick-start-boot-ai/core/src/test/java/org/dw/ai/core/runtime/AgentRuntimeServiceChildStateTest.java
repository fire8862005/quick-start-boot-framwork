package org.dw.ai.core.runtime;

import java.util.Map;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.junit.jupiter.api.Test;
import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AgentRuntimeServiceChildStateTest {

    @Test
    void shouldInitializeChildStateWithSharedRunIdAndInheritedRoot() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(
                runStore,
                checkpointStore,
                observer,
                jsonOperations,
                new AgentIdentityAllocator());

        AgentState parent = new AgentState();
        parent.bindRunContext("run-1", "planner-main", "u1", "s1", "input");
        parent.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent:run-1:planner");
        parent.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent:run-1:root");

        AgentState child = runtimeService.initializeChildState(parent,
                new AgentChildExecutionRequest("worker-analysis", "summarize", "worker", Map.of("temperature", 0)));

        assertThat(child.getRunId()).isEqualTo("run-1");
        assertThat(child.getWorkflowId()).isEqualTo("worker-analysis");
        assertThat(child.getOwnerId()).isEqualTo("u1");
        assertThat(child.getSessionId()).isEqualTo("s1");
        assertThat(child.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID)).isEqualTo("agent:run-1:planner");
        assertThat(child.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID)).isEqualTo("agent:run-1:root");
        assertThat(child.getAttribute(AgentStateAttributeKeys.AGENT_ID)).isEqualTo("agent:run-1:worker-1");
        assertThat(child.getAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES)).isEqualTo(Map.of("temperature", 0));
        assertThat(child.snapshotMessages()).singleElement().satisfies(message -> {
            assertThat(message.role()).isEqualTo(AgentMessageRole.USER);
            assertThat(message.content()).isEqualTo("summarize");
        });
    }

    @Test
    void shouldFallbackChildRootAgentIdToParentAgentIdWhenParentRootMissing() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(
                runStore,
                checkpointStore,
                observer,
                jsonOperations,
                new AgentIdentityAllocator());

        AgentState parent = new AgentState();
        parent.bindRunContext("run-1", "planner-main", "u1", "s1", "input");
        parent.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent:run-1:planner");

        AgentState child = runtimeService.initializeChildState(parent,
                new AgentChildExecutionRequest("worker-analysis", "summarize", "worker"));

        assertThat(child.getAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID)).isEqualTo("agent:run-1:planner");
        assertThat(child.getAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID)).isEqualTo("agent:run-1:planner");
    }
}
