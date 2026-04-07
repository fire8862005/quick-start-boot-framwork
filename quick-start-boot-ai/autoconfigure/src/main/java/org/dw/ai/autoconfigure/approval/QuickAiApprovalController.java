package org.dw.ai.autoconfigure.approval;

import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunView;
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

    private final QuickAiApprovalService quickAiApprovalService;

    public QuickAiApprovalController(QuickAiApprovalService quickAiApprovalService) {
        this.quickAiApprovalService = quickAiApprovalService;
    }

    @GetMapping("/{runId}")
    public AgentRunView getApproval(@PathVariable String runId, @RequestHeader HttpHeaders headers) {
        return this.quickAiApprovalService.getApproval(runId, headers);
    }

    @PostMapping("/{runId}/approve")
    public AgentResponse approve(@PathVariable String runId, @RequestHeader HttpHeaders headers) {
        return this.quickAiApprovalService.approve(runId, headers);
    }

    @PostMapping("/{runId}/reject")
    public AgentResponse reject(@PathVariable String runId, @RequestHeader HttpHeaders headers) {
        return this.quickAiApprovalService.reject(runId, headers);
    }

}
