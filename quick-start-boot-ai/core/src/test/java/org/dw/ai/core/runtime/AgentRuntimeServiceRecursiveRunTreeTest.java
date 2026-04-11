package org.dw.ai.core.runtime;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.dw.ai.api.model.AgentRunRecord;
import org.dw.ai.api.model.AgentRunRelationRecord;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunTreeView;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.CheckpointStore;
import org.dw.ai.api.port.RunStore;
import org.junit.jupiter.api.Test;
import quick.start.boot.json.api.JsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentRuntimeServiceRecursiveRunTreeTest {

    @Test
    void shouldResolveTopRootAndReturnWholeChainWhenQueryingGrandChildRun() {
        RunStore runStore = mock(RunStore.class);
        CheckpointStore checkpointStore = mock(CheckpointStore.class);
        AgentObserver observer = mock(AgentObserver.class);
        JsonOperations jsonOperations = mock(JsonOperations.class);
        AgentRuntimeService runtimeService = new AgentRuntimeService(runStore, checkpointStore, observer, jsonOperations);
        when(checkpointStore.findLatest(anyString())).thenReturn(Optional.empty());

        AgentRunRecord rootRun = new AgentRunRecord(
                "root-run",
                "root-workflow",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "root-finalize",
                "root-output",
                null,
                LocalDateTime.of(2026, 4, 11, 9, 0),
                LocalDateTime.of(2026, 4, 11, 9, 1));
        AgentRunRecord childRun = new AgentRunRecord(
                "child-run",
                "child-workflow",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "child-finalize",
                "child-output",
                null,
                LocalDateTime.of(2026, 4, 11, 9, 2),
                LocalDateTime.of(2026, 4, 11, 9, 3));
        AgentRunRecord grandChildRun = new AgentRunRecord(
                "grand-child-run",
                "grand-child-workflow",
                "u1",
                "s1",
                AgentRunStatus.COMPLETED,
                "grand-child-finalize",
                "grand-child-output",
                null,
                LocalDateTime.of(2026, 4, 11, 9, 4),
                LocalDateTime.of(2026, 4, 11, 9, 5));

        AgentRunRelationRecord rootToChild = new AgentRunRelationRecord(
                "child-run",
                "root-run",
                "root-run",
                "agent:root",
                "agent:child",
                "dispatch-root",
                "specialist",
                "default",
                "specialist",
                LocalDateTime.of(2026, 4, 11, 9, 2));
        AgentRunRelationRecord childToGrandChild = new AgentRunRelationRecord(
                "grand-child-run",
                "child-run",
                "root-run",
                "agent:child",
                "agent:grand-child",
                "dispatch-child",
                "specialist",
                "default",
                "specialist",
                LocalDateTime.of(2026, 4, 11, 9, 4));

        when(runStore.findRun("root-run")).thenReturn(Optional.of(rootRun));
        when(runStore.findRun("child-run")).thenReturn(Optional.of(childRun));
        when(runStore.findRun("grand-child-run")).thenReturn(Optional.of(grandChildRun));

        when(runStore.findRunRelation("grand-child-run")).thenReturn(Optional.of(childToGrandChild));
        when(runStore.findRunRelation("child-run")).thenReturn(Optional.of(rootToChild));
        when(runStore.findRunRelation("root-run")).thenReturn(Optional.empty());

        when(runStore.findChildRunRelations("root-run")).thenReturn(List.of(rootToChild));
        when(runStore.findChildRunRelations("child-run")).thenReturn(List.of(childToGrandChild));
        when(runStore.findChildRunRelations("grand-child-run")).thenReturn(List.of());

        AgentRunTreeView treeView = runtimeService.getRunTree("grand-child-run");

        assertThat(treeView.root().runId()).isEqualTo("root-run");
        assertThat(treeView.runs())
                .extracting(AgentRunView::runId)
                .containsExactlyInAnyOrder("child-run", "grand-child-run");
        assertThat(treeView.runs())
                .extracting(AgentRunView::runId)
                .doesNotContain("root-run");
        assertThat(treeView.relations())
                .extracting(AgentRunRelationRecord::parentRunId, AgentRunRelationRecord::childRunId)
                .containsExactlyInAnyOrder(
                        tuple("root-run", "child-run"),
                        tuple("child-run", "grand-child-run"));

        AgentRunTreeView childTreeView = runtimeService.getRunTree("child-run");

        assertThat(childTreeView.root().runId()).isEqualTo("root-run");
        assertThat(childTreeView.runs())
                .extracting(AgentRunView::runId)
                .containsExactlyInAnyOrder("child-run", "grand-child-run");
        assertThat(childTreeView.relations())
                .extracting(AgentRunRelationRecord::parentRunId, AgentRunRelationRecord::childRunId)
                .containsExactlyInAnyOrder(
                        tuple("root-run", "child-run"),
                        tuple("child-run", "grand-child-run"));
    }
}
