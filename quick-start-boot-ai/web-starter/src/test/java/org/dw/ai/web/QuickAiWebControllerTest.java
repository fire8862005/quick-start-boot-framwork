package org.dw.ai.web;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.evaluation.AgentEvaluationService;
import org.dw.ai.evaluation.model.AgentEvaluationSummary;
import org.dw.ai.evaluation.model.AgentPromptTraceRecord;
import org.dw.ai.web.autoconfigure.QuickAiWebAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "quick.ai.web.enabled=true",
        "quick.ai.approval.web.enabled=false",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2,"
                + "org.dw.ai.orchestration.liteflow.autoconfigure.QuickAiLiteflowAutoConfiguration"
})
@AutoConfigureMockMvc
class QuickAiWebControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AgentGateway agentGateway;

    @MockBean
    private AgentEvaluationService agentEvaluationService;

    @Test
    void shouldExposeRunEndpointsAndEvaluationEndpoints() throws Exception {
        when(this.agentGateway.start(any())).thenReturn(new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED,
                null, "ok", null, null));
        when(this.agentGateway.getRun("run-1")).thenReturn(new AgentRunView("run-1", "wf-1", "u1", "s1",
                AgentRunStatus.COMPLETED, null, "ok", null, LocalDateTime.now(), LocalDateTime.now(), null));
        when(this.agentGateway.resume(eq("run-1"), any())).thenReturn(new AgentResponse("run-1", "wf-1",
                AgentRunStatus.COMPLETED, null, "resumed", null, null));
        when(this.agentEvaluationService.summary()).thenReturn(new AgentEvaluationSummary(1, 1, 0, 0, 1, 2));
        when(this.agentEvaluationService.promptTraces()).thenReturn(List.of(new AgentPromptTraceRecord("run-1", "wf-1",
                "n1", "prompt", 1, 1, LocalDateTime.now())));

        this.mockMvc.perform(post("/quick-ai/api/runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workflowId\":\"wf-1\",\"ownerId\":\"u1\",\"sessionId\":\"s1\",\"input\":\"hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runId").value("run-1"));

        this.mockMvc.perform(get("/quick-ai/api/runs/run-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowId").value("wf-1"));

        this.mockMvc.perform(post("/quick-ai/api/runs/run-1/resume")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"MANUAL\",\"payload\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outputText").value("resumed"));

        this.mockMvc.perform(get("/quick-ai/api/evaluation/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRuns").value(1));

        this.mockMvc.perform(get("/quick-ai/api/evaluation/prompt-traces"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].runId").value("run-1"));
    }

    @SpringBootApplication
    @ImportAutoConfiguration(QuickAiWebAutoConfiguration.class)
    static class TestApplication {
    }

}
