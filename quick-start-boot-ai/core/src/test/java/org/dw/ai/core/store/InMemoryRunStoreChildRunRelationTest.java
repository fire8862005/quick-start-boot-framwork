package org.dw.ai.core.store;

import java.time.LocalDateTime;
import java.util.List;

import org.dw.ai.api.model.AgentRunRelationRecord;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryRunStoreChildRunRelationTest {

    @Test
    void shouldSaveAndFindRunRelationByChildRunId() {
        InMemoryRunStore runStore = new InMemoryRunStore();
        AgentRunRelationRecord relation = relation("child-run-1", "parent-run-1", LocalDateTime.now());

        runStore.saveRunRelation(relation);

        assertThat(runStore.findRunRelation("child-run-1"))
                .isPresent()
                .contains(relation);
    }

    @Test
    void shouldKeepDispatchGroupIdForSiblingChildRelations() {
        InMemoryRunStore runStore = new InMemoryRunStore();
        String dispatchGroupId = "dispatch-group-1";
        AgentRunRelationRecord relation1 = new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "root-run-1",
                "agent-parent",
                "agent-child",
                "node-dispatch",
                "dispatch",
                "route-A",
                "worker",
                dispatchGroupId,
                LocalDateTime.of(2026, 1, 1, 10, 0));
        AgentRunRelationRecord relation2 = new AgentRunRelationRecord(
                "child-run-2",
                "parent-run-1",
                "root-run-1",
                "agent-parent",
                "agent-child-2",
                "node-dispatch",
                "dispatch",
                "route-B",
                "worker",
                dispatchGroupId,
                LocalDateTime.of(2026, 1, 1, 11, 0));

        runStore.saveRunRelation(relation1);
        runStore.saveRunRelation(relation2);

        List<AgentRunRelationRecord> childRelations = runStore.findChildRunRelations("parent-run-1");

        assertThat(childRelations).hasSize(2);
        assertThat(childRelations).allMatch(record -> dispatchGroupId.equals(record.dispatchGroupId()));
    }

    @Test
    void shouldFindChildRunRelationsByParentRunId() {
        InMemoryRunStore runStore = new InMemoryRunStore();
        AgentRunRelationRecord relation1 = relation("child-run-2", "parent-run-1", LocalDateTime.of(2026, 1, 1, 10, 0));
        AgentRunRelationRecord relation2 = relation("child-run-1", "parent-run-1", LocalDateTime.of(2026, 1, 1, 10, 0));
        AgentRunRelationRecord relation3 = relation("child-run-3", "parent-run-2", LocalDateTime.of(2026, 1, 1, 12, 0));
        runStore.saveRunRelation(relation1);
        runStore.saveRunRelation(relation2);
        runStore.saveRunRelation(relation3);

        List<AgentRunRelationRecord> childRelations = runStore.findChildRunRelations("parent-run-1");

        assertThat(childRelations).containsExactly(relation2, relation1);
    }

    @Test
    void shouldMoveChildRunRelationToNewParentAtomically() {
        InMemoryRunStore runStore = new InMemoryRunStore();
        AgentRunRelationRecord original = relation("child-run-1", "parent-run-1", LocalDateTime.of(2026, 1, 1, 10, 0));
        AgentRunRelationRecord relocated = relation("child-run-1", "parent-run-2", LocalDateTime.of(2026, 1, 1, 11, 0));
        runStore.saveRunRelation(original);

        runStore.saveRunRelation(relocated);

        assertThat(runStore.findRunRelation("child-run-1")).contains(relocated);
        assertThat(runStore.findChildRunRelations("parent-run-1")).isEmpty();
        assertThat(runStore.findChildRunRelations("parent-run-2")).containsExactly(relocated);
    }

    @Test
    void shouldReturnEmptyWhenRunRelationNotExists() {
        InMemoryRunStore runStore = new InMemoryRunStore();

        assertThat(runStore.findRunRelation("missing-run")).isEmpty();
        assertThat(runStore.findChildRunRelations("missing-parent")).isEmpty();
    }

    @Test
    void shouldKeepDispatchGroupIdInRunRelation() {
        InMemoryRunStore runStore = new InMemoryRunStore();
        AgentRunRelationRecord relation = new AgentRunRelationRecord(
                "child-run-1",
                "parent-run-1",
                "root-run-1",
                "agent-parent",
                "agent-child",
                "node-dispatch",
                "dispatch",
                "route-A",
                "worker",
                "dispatch-group-1",
                LocalDateTime.now());

        runStore.saveRunRelation(relation);

        assertThat(runStore.findRunRelation("child-run-1"))
                .isPresent()
                .map(AgentRunRelationRecord::dispatchGroupId)
                .contains("dispatch-group-1");
    }

    private AgentRunRelationRecord relation(String childRunId, String parentRunId, LocalDateTime createdAt) {
        return new AgentRunRelationRecord(
                childRunId,
                parentRunId,
                "root-run-1",
                "agent-parent",
                "agent-child",
                "node-dispatch",
                "dispatch",
                "route-A",
                "worker",
                null,
                createdAt);
    }
}
