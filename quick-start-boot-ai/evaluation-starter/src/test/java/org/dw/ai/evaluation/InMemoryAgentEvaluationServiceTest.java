package org.dw.ai.evaluation;

import java.time.LocalDateTime;
import java.util.Map;

import org.dw.ai.api.model.AgentEvent;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryAgentEvaluationServiceTest {

    @Test
    void shouldAccumulateSummaryAndPromptTrace() {
        InMemoryAgentEvaluationService service = new InMemoryAgentEvaluationService();
        service.onEvent(new AgentEvent("agent.run.created", "r1", "wf1", "n1", LocalDateTime.now(), Map.of()));
        service.onEvent(new AgentEvent("agent.run.status", "r1", "wf1", "n1", LocalDateTime.now(),
                Map.of("status", "COMPLETED")));
        service.onEvent(new AgentEvent("agent.tool.executed", "r1", "wf1", "n1", LocalDateTime.now(),
                Map.of("toolName", "echo", "success", true)));
        service.onEvent(new AgentEvent("agent.memory.hit", "r1", "wf1", "n1", LocalDateTime.now(),
                Map.of("hitCount", 2)));
        service.onEvent(new AgentEvent("agent.model.invoke", "r1", "wf1", "n1", LocalDateTime.now(),
                Map.of("messageCount", 3, "toolCount", 1, "systemPrompt", "hello")));

        assertThat(service.summary().totalRuns()).isEqualTo(1);
        assertThat(service.summary().completedRuns()).isEqualTo(1);
        assertThat(service.summary().toolExecutedCount()).isEqualTo(1);
        assertThat(service.summary().memoryHitCount()).isEqualTo(2);
        assertThat(service.promptTraces()).hasSize(1);
        assertThat(service.promptTraces("r1").get(0).systemPrompt()).isEqualTo("hello");
    }

}
