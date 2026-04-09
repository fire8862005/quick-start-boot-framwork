package org.dw.ai.web;

import java.time.LocalDateTime;
import java.util.List;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.evaluation.AgentEvaluationService;
import org.dw.ai.evaluation.model.AgentEvaluationSummary;
import org.dw.ai.evaluation.model.AgentPromptTraceRecord;
import org.dw.ai.web.autoconfigure.QuickAiWebAutoConfiguration;
import org.dw.ai.web.service.QuickAiSseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Evaluation 调试接口鉴权测试。
 */
@SpringBootTest(properties = {
        "quick.ai.web.enabled=true",
        "quick.ai.web.evaluation.enabled=true",
        "quick.ai.web.evaluation.auth-mode=TOKEN",
        "quick.ai.web.evaluation.auth-token=test-eval-token",
        "quick.ai.approval.web.enabled=false",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2,"
                + "org.dw.ai.orchestration.liteflow.autoconfigure.QuickAiLiteflowAutoConfiguration"
})
@AutoConfigureMockMvc
class QuickAiEvaluationControllerTest {

    private static final String EVALUATION_HEADER = "X-Quick-AI-Evaluation-Token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AgentGateway agentGateway;

    @MockitoBean
    private QuickAiSseService quickAiSseService;

    @MockitoBean
    private AgentEvaluationService agentEvaluationService;

    @Test
    void shouldRequireTokenWhenEvaluationEndpointsEnabled() throws Exception {
        when(this.agentEvaluationService.summary()).thenReturn(new AgentEvaluationSummary(1, 1, 0, 0, 1, 2, 5, 2, 120));
        when(this.agentEvaluationService.promptTraces()).thenReturn(List.of(new AgentPromptTraceRecord("run-1", "wf-1",
                "n1", "prompt", 1, 1, LocalDateTime.now())));

        this.mockMvc.perform(get("/quick-ai/api/evaluation/summary"))
                .andExpect(status().isUnauthorized());

        this.mockMvc.perform(get("/quick-ai/api/evaluation/summary")
                        .header(EVALUATION_HEADER, "test-eval-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRuns").value(1))
                .andExpect(jsonPath("$.tokenCount").value(5))
                .andExpect(jsonPath("$.toolCallCount").value(2))
                .andExpect(jsonPath("$.averageFirstTokenLatencyMillis").value(120));

        this.mockMvc.perform(get("/quick-ai/api/evaluation/prompt-traces")
                        .header(EVALUATION_HEADER, "test-eval-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].runId").value("run-1"));
    }

    @SpringBootApplication
    @ImportAutoConfiguration(QuickAiWebAutoConfiguration.class)
    static class TestApplication {
    }

}
