package org.dw.ai.sample.approvalnotifier;

import java.util.Map;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ResumeCommand;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/sample/approval-notifier")
public class ApprovalNotifierController {

    private final AgentGateway agentGateway;

    public ApprovalNotifierController(AgentGateway agentGateway) {
        this.agentGateway = agentGateway;
    }

    @PostMapping("/request")
    public AgentResponse createApproval(@RequestBody ApprovalNotifierRequest request) {
        return this.agentGateway.start(new AgentRequest("approval-notifier-demo", request.ownerId(), request.sessionId(),
                request.input()));
    }

    @PostMapping("/runs/{runId}/approve")
    public AgentResponse approve(@PathVariable String runId) {
        return this.agentGateway.resume(runId, ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of()));
    }

    @PostMapping("/runs/{runId}/reject")
    public AgentResponse reject(@PathVariable String runId) {
        return this.agentGateway.resume(runId, ResumeCommand.approval(ApprovalDecision.REJECTED, Map.of()));
    }

    public record ApprovalNotifierRequest(String ownerId, String sessionId, String input) {
    }

}
