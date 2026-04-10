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
    void shouldFindChildRunRelationsByParentRunId() {
        InMemoryRunStore runStore = new InMemoryRunStore();
        AgentRunRelationRecord relation1 = relation("child-run-1", "parent-run-1", LocalDateTime.of(2026, 1, 1, 10, 0));
        AgentRunRelationRecord relation2 = relation("child-run-2", "parent-run-1", LocalDateTime.of(2026, 1, 1, 11, 0));
        AgentRunRelationRecord relation3 = relation("child-run-3", "parent-run-2", LocalDateTime.of(2026, 1, 1, 12, 0));
        runStore.saveRunRelation(relation1);
        runStore.saveRunRelation(relation2);
        runStore.saveRunRelation(relation3);

        List<AgentRunRelationRecord> childRelations = runStore.findChildRunRelations("parent-run-1");

        assertThat(childRelations).containsExactly(relation1, relation2);
    }

    @Test
    void shouldReturnEmptyWhenRunRelationNotExists() {
        InMemoryRunStore runStore = new InMemoryRunStore();

        assertThat(runStore.findRunRelation("missing-run")).isEmpty();
        assertThat(runStore.findChildRunRelations("missing-parent")).isEmpty();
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
                createdAt);
    }
}
