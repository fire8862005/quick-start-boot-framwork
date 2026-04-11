package org.dw.ai.autoconfigure.approval;

import java.util.List;
import java.util.Map;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.ApprovalGateway;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QuickAiApprovalServiceTest {

    @Test
    void shouldUseApprovalGatewayWhenBuildingResumeCommand() {
        AgentGateway agentGateway = mock(AgentGateway.class);
        ApprovalGateway approvalGateway = mock(ApprovalGateway.class);
        ApprovalWebRequestAuthorizer requestAuthorizer = mock(ApprovalWebRequestAuthorizer.class);
        QuickAiApprovalService service = new QuickAiApprovalService(agentGateway, approvalGateway, requestAuthorizer);
        ResumeCommand inputCommand = ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of());
        ResumeCommand actualCommand = ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("runId", "run-1"));
        AgentResponse response = new AgentResponse("run-1", "wf-1", AgentRunStatus.COMPLETED, null, "ok", null, null,
                List.of());
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Quick-AI-Approval-Token", "test");

        when(approvalGateway.toResumeCommand("run-1", inputCommand)).thenReturn(actualCommand);
        when(agentGateway.resume("run-1", actualCommand)).thenReturn(response);

        AgentResponse actual = service.approve("run-1", headers);

        assertThat(actual).isEqualTo(response);
        verify(requestAuthorizer).authorize(eq(headers));
        verify(approvalGateway).toResumeCommand("run-1", inputCommand);
        verify(agentGateway).resume("run-1", actualCommand);
    }

}
