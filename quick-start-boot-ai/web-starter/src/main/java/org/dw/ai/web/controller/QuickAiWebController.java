package org.dw.ai.web.controller;

import jakarta.validation.Valid;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.web.dto.AgentRunRequest;
import org.dw.ai.web.dto.ResumeRunRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 标准 HTTP 接口模板。
 */
@RestController
@RequestMapping("${quick.ai.web.base-path:/quick-ai/api}/runs")
public class QuickAiWebController {

    private final AgentGateway agentGateway;

    public QuickAiWebController(AgentGateway agentGateway) {
        this.agentGateway = agentGateway;
    }

    @PostMapping
    public AgentResponse start(@Valid @RequestBody AgentRunRequest request) {
        return this.agentGateway.start(new AgentRequest(request.workflowId(), request.ownerId(), request.sessionId(),
                request.input(), request.attributes() == null ? java.util.Map.of() : request.attributes()));
    }

    @GetMapping("/{runId}")
    public AgentRunView getRun(@PathVariable String runId) {
        return this.agentGateway.getRun(runId);
    }

    @PostMapping("/{runId}/resume")
    public AgentResponse resume(@PathVariable String runId, @Valid @RequestBody ResumeRunRequest request) {
        return this.agentGateway.resume(runId, request.toCommand());
    }

}
