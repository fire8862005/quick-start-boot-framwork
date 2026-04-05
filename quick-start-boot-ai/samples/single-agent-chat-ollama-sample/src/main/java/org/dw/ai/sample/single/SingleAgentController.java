package org.dw.ai.sample.single;

import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/sample/agent")
public class SingleAgentController {

    private final AgentGateway agentGateway;

    public SingleAgentController(AgentGateway agentGateway) {
        this.agentGateway = agentGateway;
    }

    @PostMapping("/chat")
    public AgentResponse chat(@RequestBody ChatRequest request) {
        return this.agentGateway.start(new AgentRequest("single-agent-chat", request.ownerId(), request.sessionId(),
                request.input()));
    }

    @PostMapping("/workflows/{workflowId}")
    public AgentResponse invokeWorkflow(@PathVariable String workflowId, @RequestBody ChatRequest request) {
        return this.agentGateway.start(new AgentRequest(workflowId, request.ownerId(), request.sessionId(), request.input()));
    }

    public record ChatRequest(String ownerId, String sessionId, String input) {
    }

}
