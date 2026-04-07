package org.dw.ai.autoconfigure.approval;

import java.util.Map;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.ApprovalGateway;
import org.springframework.http.HttpHeaders;

/**
 * 审批入口适配服务。
 * <p>
 * 这里统一收口审批接口的鉴权和恢复命令构造，让 Controller 只负责 HTTP 路由。
 */
public class QuickAiApprovalService {

    private final AgentGateway agentGateway;

    private final ApprovalGateway approvalGateway;

    private final ApprovalWebRequestAuthorizer requestAuthorizer;

    public QuickAiApprovalService(AgentGateway agentGateway,
                                  ApprovalGateway approvalGateway,
                                  ApprovalWebRequestAuthorizer requestAuthorizer) {
        this.agentGateway = agentGateway;
        this.approvalGateway = approvalGateway;
        this.requestAuthorizer = requestAuthorizer;
    }

    public AgentRunView getApproval(String runId, HttpHeaders headers) {
        authorize(headers);
        return this.agentGateway.getRun(runId);
    }

    public AgentResponse approve(String runId, HttpHeaders headers) {
        authorize(headers);
        return resume(runId, ApprovalDecision.APPROVED);
    }

    public AgentResponse reject(String runId, HttpHeaders headers) {
        authorize(headers);
        return resume(runId, ApprovalDecision.REJECTED);
    }

    private void authorize(HttpHeaders headers) {
        this.requestAuthorizer.authorize(headers);
    }

    private AgentResponse resume(String runId, ApprovalDecision decision) {
        ResumeCommand command = this.approvalGateway.toResumeCommand(runId, ResumeCommand.approval(decision, Map.of()));
        return this.agentGateway.resume(runId, command);
    }

}
