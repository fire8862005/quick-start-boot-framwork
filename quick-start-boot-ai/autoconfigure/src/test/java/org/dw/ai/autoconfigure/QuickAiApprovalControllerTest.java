package org.dw.ai.autoconfigure;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.autoconfigure.approval.QuickAiApprovalService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "quick.ai.approval.web.enabled=true",
        "quick.ai.approval.web.base-path=/quick-ai/approvals",
        "quick.ai.approval.web.auth-mode=TOKEN",
        "quick.ai.approval.web.auth-token=test-approval-token",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2"
})
@AutoConfigureMockMvc
@ImportAutoConfiguration(QuickAiAutoConfiguration.class)
class QuickAiApprovalControllerTest {

    private static final String APPROVAL_HEADER = "X-Quick-AI-Approval-Token";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private QuickAiApprovalService quickAiApprovalService;

    @Test
    void shouldExposeApprovalQueryAndCallbacks() throws Exception {
        ApprovalRequest approvalRequest = new ApprovalRequest("a1", "run-1", "wf-1", "审批标题", "审批消息",
                LocalDateTime.now(), Map.of());
        AgentRunView runView = new AgentRunView("run-1", "wf-1", "u1", "s1", AgentRunStatus.WAITING_APPROVAL,
                "agentApprovalCmp", null, null, LocalDateTime.now(), LocalDateTime.now(), approvalRequest, List.of());
        AgentResponse approved = new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "ok", null, null,
                List.of());

        when(this.quickAiApprovalService.getApproval(eq("run-1"), any()))
                .thenReturn(runView);
        when(this.quickAiApprovalService.approve(eq("run-1"), any()))
                .thenReturn(approved);
        when(this.quickAiApprovalService.reject(eq("run-1"), any()))
                .thenReturn(new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "rejected", null, null,
                        List.of()));

        this.mockMvc.perform(get("/quick-ai/approvals/run-1")
                        .header(APPROVAL_HEADER, "test-approval-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runId").value("run-1"))
                .andExpect(jsonPath("$.pendingApproval.title").value("审批标题"));

        this.mockMvc.perform(post("/quick-ai/approvals/run-1/approve")
                        .header(APPROVAL_HEADER, "test-approval-token")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        this.mockMvc.perform(post("/quick-ai/approvals/run-1/reject")
                        .header(APPROVAL_HEADER, "test-approval-token")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outputText").value("rejected"));
    }

    @Test
    void shouldRejectApprovalCallbacksWhenTokenMissing() throws Exception {
        when(this.quickAiApprovalService.getApproval(eq("run-1"), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.UNAUTHORIZED, "审批接口鉴权失败"));
        this.mockMvc.perform(get("/quick-ai/approvals/run-1"))
                .andExpect(status().isUnauthorized());
    }

    @SpringBootApplication(scanBasePackageClasses = QuickAiAutoConfiguration.class)
    static class TestApplication {
    }

}
