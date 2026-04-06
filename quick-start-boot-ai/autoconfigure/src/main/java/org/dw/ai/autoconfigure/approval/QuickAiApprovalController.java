package org.dw.ai.autoconfigure.approval;

import java.util.Map;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ResumeCommand;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内置审批回调控制器。
 */
@RestController
@RequestMapping("${quick.ai.approval.web.base-path:/quick-ai/approvals}")
public class QuickAiApprovalController {

    private final AgentGateway agentGateway;

    private final ApprovalWebRequestAuthorizer requestAuthorizer;

    public QuickAiApprovalController(AgentGateway agentGateway, ApprovalWebRequestAuthorizer requestAuthorizer) {
        this.agentGateway = agentGateway;
        this.requestAuthorizer = requestAuthorizer;
    }

    @GetMapping("/{runId}")
    public AgentRunView getApproval(@PathVariable String runId, @RequestHeader HttpHeaders headers) {
        this.requestAuthorizer.authorize(headers);
        return this.agentGateway.getRun(runId);
    }

    @PostMapping("/{runId}/approve")
    public AgentResponse approve(@PathVariable String runId, @RequestHeader HttpHeaders headers) {
        this.requestAuthorizer.authorize(headers);
        return this.agentGateway.resume(runId, ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of()));
    }

    @PostMapping("/{runId}/reject")
    public AgentResponse reject(@PathVariable String runId, @RequestHeader HttpHeaders headers) {
        this.requestAuthorizer.authorize(headers);
        return this.agentGateway.resume(runId, ResumeCommand.approval(ApprovalDecision.REJECTED, Map.of()));
    }

}
