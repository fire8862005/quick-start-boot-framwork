package org.dw.ai.web;

import java.time.LocalDateTime;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunTreeView;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.web.autoconfigure.QuickAiWebAutoConfiguration;
import org.dw.ai.web.service.QuickAiSseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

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

    @MockitoBean
    private AgentGateway agentGateway;

    @MockitoBean
    private QuickAiSseService quickAiSseService;

    @Test
    void shouldExposeRunEndpointsButKeepEvaluationEndpointsClosedByDefault() throws Exception {
        when(this.agentGateway.start(any())).thenReturn(new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED,
                null, "ok", null, null, null));
        when(this.agentGateway.getRun("run-1")).thenReturn(new AgentRunView("run-1", "wf-1", "u1", "s1",
                AgentRunStatus.WAITING_CHILD, null, "ok", null, LocalDateTime.now(), LocalDateTime.now(), null, "child-run-1"));
        when(this.agentGateway.getRunTree("run-1")).thenReturn(new AgentRunTreeView(
                new AgentRunView("run-1", "wf-1", "u1", "s1",
                        AgentRunStatus.WAITING_CHILD, null, "ok", null, LocalDateTime.now(), LocalDateTime.now(), null, "child-run-1"),
                java.util.List.of(new AgentRunView("child-run-1", "worker-analysis", "u1", "s1",
                        AgentRunStatus.INTERRUPTED, null, null, "child waiting", LocalDateTime.now(), LocalDateTime.now(), null, null)),
                java.util.List.of()));
        when(this.agentGateway.resume(eq("run-1"), any())).thenReturn(new AgentResponse("run-1", "wf-1",
                AgentRunStatus.COMPLETED, null, "resumed", null, null, null));

        this.mockMvc.perform(post("/quick-ai/api/runs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"workflowId\":\"wf-1\",\"ownerId\":\"u1\",\"sessionId\":\"s1\",\"input\":\"hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runId").value("run-1"));

        this.mockMvc.perform(get("/quick-ai/api/runs/run-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowId").value("wf-1"))
                .andExpect(jsonPath("$.waitingChildRunId").value("child-run-1"));

        this.mockMvc.perform(get("/quick-ai/api/runs/run-1/tree"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.root.runId").value("run-1"))
                .andExpect(jsonPath("$.runs[0].runId").value("child-run-1"));

        this.mockMvc.perform(post("/quick-ai/api/runs/run-1/resume")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"MANUAL\",\"payload\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outputText").value("resumed"));

        this.mockMvc.perform(get("/quick-ai/api/evaluation/summary"))
                .andExpect(status().isNotFound());
    }

    @SpringBootApplication
    @ImportAutoConfiguration(QuickAiWebAutoConfiguration.class)
    static class TestApplication {
    }

}
