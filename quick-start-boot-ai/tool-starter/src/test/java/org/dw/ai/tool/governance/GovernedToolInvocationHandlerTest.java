package org.dw.ai.tool.governance;

import java.util.List;
import java.util.concurrent.Executors;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.dw.ai.api.annotation.AgentTool;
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

class GovernedToolInvocationHandlerTest {

    @Test
    void shouldBlockToolWhenApprovalRequired() {
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());
        AgentToolRegistry registry = new AgentToolRegistry(List.of(new ApprovalToolBean()), jsonOperations,
                Validation.buildDefaultValidatorFactory().getValidator());
        QuickAiToolGovernanceProperties properties = new QuickAiToolGovernanceProperties();
        GovernedToolInvocationHandler handler = new GovernedToolInvocationHandler(Executors.newCachedThreadPool(),
                new InMemoryToolIdempotencyStore(), properties);

        AgentToolCallResult result = handler.execute(new AgentState(), registry,
                new AgentToolCallRequest("t1", "approvalTool", "{}"),
                new AgentToolExecutionContext("run1", "wf1", "u1", "s1", "node1"));

        assertThat(result.success()).isFalse();
        assertThat(result.errorMessage()).contains("审批策略");
    }

    @Test
    void shouldReuseIdempotentResult() {
        JsonOperations jsonOperations = new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules());
        CountingToolBean bean = new CountingToolBean();
        AgentToolRegistry registry = new AgentToolRegistry(List.of(bean), jsonOperations,
                Validation.buildDefaultValidatorFactory().getValidator());
        QuickAiToolGovernanceProperties properties = new QuickAiToolGovernanceProperties();
        GovernedToolInvocationHandler handler = new GovernedToolInvocationHandler(Executors.newCachedThreadPool(),
                new InMemoryToolIdempotencyStore(), properties);

        AgentState state = new AgentState();
        state.setRunId("run2");
        AgentToolCallRequest request = new AgentToolCallRequest("t2", "idempotentTool", "{}");
        AgentToolExecutionContext context = new AgentToolExecutionContext("run2", "wf2", "u2", "s2", "node2");

        handler.execute(state, registry, request, context);
        handler.execute(state, registry, request, context);

        assertThat(bean.count).isEqualTo(1);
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

}
