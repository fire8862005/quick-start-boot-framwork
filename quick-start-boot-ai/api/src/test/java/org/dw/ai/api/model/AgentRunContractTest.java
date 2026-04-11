package org.dw.ai.api.model;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.api.port.RunStore;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AgentRunContractTest {

    @Test
    void shouldExposeWaitingChildRunStatus() {
        assertThat(AgentRunStatus.valueOf("WAITING_CHILD"))
                .isEqualTo(AgentRunStatus.WAITING_CHILD);
    }

    @Test
    void shouldExposeChildRunRelationRecordContract() {
        AgentRunRelationRecord relation = new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "root-run-1",
                "agent-parent",
                "agent-child",
                "routerDispatchCmp",
                "router-specialist",
                "time",
                "time-specialist",
                LocalDateTime.of(2026, 4, 10, 10, 0));

        assertThat(relation.childRunId()).isEqualTo("child-run-1");
        assertThat(relation.parentRunId()).isEqualTo("parent-run-1");
        assertThat(relation.dispatchType()).isEqualTo("router-specialist");
    }

    @Test
    void shouldExposeParallelChildQueryContract() {
        AgentRunRelationRecord relation = new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "root-run-1",
                "agent-parent",
                "agent-child-1",
                "parallelDispatchCmp",
                "parallel-child",
                "research",
                null,
                "dispatch-group-1",
                LocalDateTime.of(2026, 4, 10, 10, 0));

        AgentRunView parent = new AgentRunView(
                "parent-run-1",
                "parallel-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parallelDispatchCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 0),
                LocalDateTime.of(2026, 4, 10, 10, 1),
                null,
                List.of("child-run-1", "child-run-2"));
        AgentResponse response = new AgentResponse(
                "parent-run-1",
                "parallel-main",
                AgentRunStatus.WAITING_CHILD,
                "parallelDispatchCmp",
                null,
                null,
                null,
                List.of("child-run-1", "child-run-2"));

        assertThat(relation.dispatchGroupId()).isEqualTo("dispatch-group-1");
        assertThat(parent.waitingChildRunIds()).containsExactly("child-run-1", "child-run-2");
        assertThat(response.waitingChildRunIds()).containsExactly("child-run-1", "child-run-2");
        assertThatThrownBy(parent::waitingChildRunId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("waitingChildRunIds");
        assertThatThrownBy(response::waitingChildRunId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("waitingChildRunIds");
    }

    @Test
    void shouldExposeChildDispatchResultContract() {
        AgentResponse childResponse = new AgentResponse(
                "child-run-1",
                "worker-analysis",
                AgentRunStatus.INTERRUPTED,
                "childInterruptCmp",
                null,
                "child waiting",
                null,
                List.of());
        AgentChildDispatchResult result = new AgentChildDispatchResult(
                "agent-child",
                "parent-run-1",
                "agent-parent",
                "root-run-1",
                "agent-root",
                childResponse);

        assertThat(result.childResponse().runId()).isEqualTo("child-run-1");
        assertThat(result.childResponse().status()).isEqualTo(AgentRunStatus.INTERRUPTED);
    }

    @Test
    void shouldExposeRunViewAndRunTreeContract() {
        AgentRunView root = new AgentRunView(
                "parent-run-1",
                "router-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "routerDispatchCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 0),
                LocalDateTime.of(2026, 4, 10, 10, 1),
                null,
                List.of("child-run-1"));
        AgentRunView child = new AgentRunView(
                "child-run-1",
                "time-specialist",
                "u1",
                "s1",
                AgentRunStatus.INTERRUPTED,
                "childInterruptCmp",
                null,
                "child waiting",
                LocalDateTime.of(2026, 4, 10, 10, 0),
                LocalDateTime.of(2026, 4, 10, 10, 2),
                null,
                List.of());
        AgentRunRelationRecord relation = new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "root-run-1",
                "agent-parent",
                "agent-child",
                "routerDispatchCmp",
                "router-specialist",
                "time",
                "time-specialist",
                LocalDateTime.of(2026, 4, 10, 10, 0));
        AgentRunTreeView treeView = new AgentRunTreeView(root, List.of(child), List.of(relation));

        assertThat(root.waitingChildRunId()).isEqualTo("child-run-1");
        assertThat(treeView.root().runId()).isEqualTo("parent-run-1");
        assertThat(treeView.runs()).extracting(AgentRunView::runId).containsExactly("child-run-1");
        assertThat(treeView.relations()).singleElement().satisfies(runRelation ->
                assertThat(runRelation.dispatchNodeId()).isEqualTo("routerDispatchCmp"));
    }

    @Test
    void shouldRespectWaitingChildRunIdCardinality() {
        AgentRunView multiView = new AgentRunView(
                "parent-run-2",
                "parallel-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parallelDispatchCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 5),
                LocalDateTime.of(2026, 4, 10, 10, 6),
                null,
                List.of("child-run-1", "child-run-2"));
        AgentRunView singleView = new AgentRunView(
                "parent-run-3",
                "parallel-main",
                "u1",
                "s1",
                AgentRunStatus.WAITING_CHILD,
                "parallelDispatchCmp",
                null,
                null,
                LocalDateTime.of(2026, 4, 10, 10, 7),
                LocalDateTime.of(2026, 4, 10, 10, 8),
                null,
                "child-run-3");
        AgentResponse multiResponse = new AgentResponse(
                "parent-run-2",
                "parallel-main",
                AgentRunStatus.WAITING_CHILD,
                "parallelDispatchCmp",
                null,
                null,
                null,
                List.of("child-run-1", "child-run-2"));
        AgentResponse singleResponse = new AgentResponse(
                "parent-run-3",
                "parallel-main",
                AgentRunStatus.WAITING_CHILD,
                "parallelDispatchCmp",
                null,
                null,
                null,
                "child-run-3");

        assertThatThrownBy(multiView::waitingChildRunId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("waitingChildRunIds");
        assertThatThrownBy(multiResponse::waitingChildRunId)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("waitingChildRunIds");
        assertThat(singleView.waitingChildRunId()).isEqualTo("child-run-3");
        assertThat(singleResponse.waitingChildRunId()).isEqualTo("child-run-3");
    }

    @Test
    void shouldKeepDispatchGroupIdNullForLegacyRelationConstructor() {
        AgentRunRelationRecord legacyRelation = new AgentRunRelationRecord(
                "child-run-legacy",
                "parent-run-legacy",
                "root-run-legacy",
                "agent-parent",
                "agent-child",
                "dispatchCmp",
                "worker",
                "route-key-legacy",
                "specialist-legacy",
                LocalDateTime.of(2026, 4, 10, 10, 10));

        assertThat(legacyRelation.dispatchGroupId()).isNull();
    }

    @Test
    void shouldExposeRelationAndGatewayPortContracts() throws NoSuchMethodException {
        Method saveRunRelation = RunStore.class.getMethod("saveRunRelation", AgentRunRelationRecord.class);
        Method findRunRelation = RunStore.class.getMethod("findRunRelation", String.class);
        Method findChildRunRelations = RunStore.class.getMethod("findChildRunRelations", String.class);
        Method execute = ChildAgentExecutor.class.getMethod("execute", AgentState.class, AgentChildExecutionRequest.class);
        Method getRunTree = AgentGateway.class.getMethod("getRunTree", String.class);

        assertThat(saveRunRelation.getReturnType()).isEqualTo(Void.TYPE);
        assertThat(findRunRelation.getReturnType()).isEqualTo(java.util.Optional.class);
        assertThat(findChildRunRelations.getReturnType()).isEqualTo(List.class);
        assertThat(execute.getReturnType()).isEqualTo(AgentChildDispatchResult.class);
        assertThat(getRunTree.getReturnType()).isEqualTo(AgentRunTreeView.class);
    }

    @Test
    void shouldExposeWaitingChildRunIdInAgentResponse() {
        AgentResponse response = new AgentResponse(
                "run-1",
                "wf-1",
                AgentRunStatus.WAITING_CHILD,
                "dispatchCmp",
                "partial",
                null,
                null,
                "child-run-1");

        assertThat(response.waitingChildRunId()).isEqualTo("child-run-1");
    }

    @Test
    void shouldKeepChildExecutorRequestContractStable() {
        AgentChildExecutionRequest request = new AgentChildExecutionRequest(
                "worker-analysis",
                "summarize user intent",
                "worker",
                Map.of("temperature", 0));

        assertThat(request.workflowId()).isEqualTo("worker-analysis");
        assertThat(request.attributes()).containsEntry("temperature", 0);
    }
}
