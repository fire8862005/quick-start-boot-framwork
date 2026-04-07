package org.dw.ai.core.runtime;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.dw.ai.api.model.AgentMemoryRecord;
import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.ApprovalRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AgentState 并发收敛专项测试。
 */
class AgentStateConcurrencyTest {

    @Test
    void shouldAdvanceCheckpointSequenceAtomically() throws Exception {
        AgentState state = new AgentState();
        ExecutorService executorService = Executors.newFixedThreadPool(8);
        ConcurrentSkipListSet<Long> sequences = new ConcurrentSkipListSet<>();
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            tasks.add(() -> {
                sequences.add(state.advanceCheckpointSequence());
                return null;
            });
        }

        try {
            executorService.invokeAll(tasks);
        }
        finally {
            executorService.shutdown();
            executorService.awaitTermination(10, TimeUnit.SECONDS);
        }

        assertThat(state.getCheckpointSequence()).isEqualTo(100L);
        assertThat(sequences).hasSize(100);
        assertThat(sequences.first()).isEqualTo(1L);
        assertThat(sequences.last()).isEqualTo(100L);
    }

    @Test
    void shouldSnapshotNestedMetadataDefensively() {
        AgentState state = new AgentState();
        Map<String, Object> messageMetadata = new LinkedHashMap<>();
        messageMetadata.put("tone", "brief");
        Map<String, Object> approvalMetadata = new LinkedHashMap<>();
        approvalMetadata.put("toolCallId", "tc-1");
        Map<String, Object> memoryMetadata = new LinkedHashMap<>();
        memoryMetadata.put("source", "profile");

        state.appendMessage(new AgentMessage(AgentMessageRole.USER, "hello", messageMetadata));
        state.awaitApproval(new ApprovalRequest("ap-1", "run-1", "wf-1", "审批", "请确认", LocalDateTime.now(),
                approvalMetadata));
        state.replaceRetrievedMemories(List.of(new AgentMemoryRecord("m-1", "u1", "s1", "偏好：简洁", "preference", 8,
                LocalDateTime.now(), memoryMetadata)));

        AgentStateSnapshot snapshot = AgentStateSnapshot.fromState(state);
        messageMetadata.put("tone", "verbose");
        approvalMetadata.put("toolCallId", "tc-2");
        memoryMetadata.put("source", "mutated");

        assertThat(snapshot.messages()).singleElement()
                .extracting(AgentMessage::metadata)
                .matches(metadata -> "brief".equals(((Map<?, ?>) metadata).get("tone")));
        assertThat(snapshot.pendingApproval().metadata()).containsEntry("toolCallId", "tc-1");
        assertThat(snapshot.retrievedMemories()).singleElement()
                .extracting(AgentMemoryRecord::metadata)
                .matches(metadata -> "profile".equals(((Map<?, ?>) metadata).get("source")));
    }

}
