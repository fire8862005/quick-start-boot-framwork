package org.dw.ai.tool.governance;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.exception.AgentExecutionInterruptException;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentToolApprovalMode;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.dw.ai.api.model.AgentToolRiskLevel;
import org.dw.ai.core.tool.AgentToolRegistry;
import org.dw.ai.tool.governance.config.QuickAiToolGovernanceProperties;
import org.junit.jupiter.api.Test;
import quick.start.boot.json.api.JsonOperations;
import quick.start.boot.json.core.support.DefaultJsonOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GovernedToolInvocationHandlerTest {

    @Test
    void shouldInterruptToolWhenApprovalRequired() {
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());
        AgentToolRegistry registry = new AgentToolRegistry(List.of(new ApprovalToolBean()), jsonOperations,
                Validation.buildDefaultValidatorFactory().getValidator());
        QuickAiToolGovernanceProperties properties = new QuickAiToolGovernanceProperties();
        CapturingApprovalGateway approvalGateway = new CapturingApprovalGateway();
        GovernedToolInvocationHandler handler = new GovernedToolInvocationHandler(Executors.newCachedThreadPool(),
                new InMemoryToolIdempotencyStore(32), properties, approvalGateway);

        AgentState state = new AgentState();
        state.bindRunContext("run1", null, null, null, null);
        assertThatThrownBy(() -> handler.execute(state, registry,
                new AgentToolCallRequest("t1", "approvalTool", "{}"),
                new AgentToolExecutionContext("run1", "wf1", "u1", "s1", "node1")))
                .isInstanceOf(AgentExecutionInterruptException.class)
                .hasMessageContaining("需要审批");
        assertThat(approvalGateway.lastRequest()).isNotNull();
        assertThat(approvalGateway.lastRequest().metadata()).containsEntry("toolCallId", "t1");
    }

    @Test
    void shouldReuseIdempotentResult() {
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());
        CountingToolBean bean = new CountingToolBean();
        AgentToolRegistry registry = new AgentToolRegistry(List.of(bean), jsonOperations,
                Validation.buildDefaultValidatorFactory().getValidator());
        QuickAiToolGovernanceProperties properties = new QuickAiToolGovernanceProperties();
        CapturingApprovalGateway approvalGateway = new CapturingApprovalGateway();
        GovernedToolInvocationHandler handler = new GovernedToolInvocationHandler(Executors.newCachedThreadPool(),
                new InMemoryToolIdempotencyStore(32), properties, approvalGateway);

        AgentState state = new AgentState();
        state.bindRunContext("run2", null, null, null, null);
        AgentToolCallRequest request = new AgentToolCallRequest("t2", "idempotentTool", "{}");
        AgentToolExecutionContext context = new AgentToolExecutionContext("run2", "wf2", "u2", "s2", "node2");

        handler.execute(state, registry, request, context);
        handler.execute(state, registry, request, context);

        assertThat(bean.count).isEqualTo(1);
    }

    @Test
    void shouldReturnReadableFailureWhenToolApprovalRejected() {
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());
        AgentToolRegistry registry = new AgentToolRegistry(List.of(new ApprovalToolBean()), jsonOperations,
                Validation.buildDefaultValidatorFactory().getValidator());
        QuickAiToolGovernanceProperties properties = new QuickAiToolGovernanceProperties();
        AgentState state = new AgentState();
        state.putAttribute(AgentStateAttributeKeys.toolApprovalDecision("t3"), ApprovalDecision.REJECTED);
        GovernedToolInvocationHandler handler = new GovernedToolInvocationHandler(
                Executors.newCachedThreadPool(),
                new InMemoryToolIdempotencyStore(32),
                properties,
                new CapturingApprovalGateway());

        AgentToolCallResult result = handler.execute(state, registry,
                new AgentToolCallRequest("t3", "approvalTool", "{}"),
                new AgentToolExecutionContext("run3", "wf3", "u3", "s3", "node3"));

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("审批未通过");
    }

    static class ApprovalToolBean {

        @AgentTool(name = "approvalTool", description = "需要审批的工具", approvalMode = AgentToolApprovalMode.REQUIRED,
                riskLevel = AgentToolRiskLevel.HIGH)
        public String run() {
            return "ok";
        }
    }

    static class CountingToolBean {

        private int count = 0;

        @AgentTool(name = "idempotentTool", description = "幂等工具", idempotent = true)
        public String run() {
            this.count++;
            return "ok";
        }
    }

    static class CapturingApprovalGateway implements org.dw.ai.api.port.ApprovalGateway {

        private final AtomicReference<ApprovalRequest> lastRequest = new AtomicReference<>();

        @Override
        public void submit(ApprovalRequest request) {
            this.lastRequest.set(request);
        }

        @Override
        public org.dw.ai.api.model.ResumeCommand toResumeCommand(String runId, org.dw.ai.api.model.ResumeCommand decision) {
            return decision;
        }

        ApprovalRequest lastRequest() {
            return this.lastRequest.get();
        }
    }

}
