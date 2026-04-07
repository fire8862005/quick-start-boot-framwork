package org.dw.ai.tool.governance.autoconfigure;

import jakarta.validation.Validation;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.autoconfigure.QuickAiAutoConfiguration;
import org.dw.ai.core.tool.ToolInvocationHandler;
import org.dw.ai.tool.governance.GovernedToolInvocationHandler;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import quick.start.boot.json.api.JsonOperations;
import quick.start.boot.json.core.support.DefaultJsonOperations;

import com.fasterxml.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 工具治理自动装配测试。
 */
class QuickAiToolGovernanceAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(QuickAiToolGovernanceAutoConfiguration.class, QuickAiAutoConfiguration.class))
            .withBean(JsonOperations.class, () -> new DefaultJsonOperations(new ObjectMapper().findAndRegisterModules()))
            .withBean(jakarta.validation.Validator.class,
                    () -> Validation.buildDefaultValidatorFactory().getValidator())
            .withBean(ApprovalGateway.class, CapturingApprovalGateway::new);

    @Test
    void shouldPreferGovernedToolInvocationHandlerWhenToolStarterPresent() {
        this.contextRunner.run(context -> {
            assertThat(context).hasSingleBean(ToolInvocationHandler.class);
            assertThat(context.getBean(ToolInvocationHandler.class)).isInstanceOf(GovernedToolInvocationHandler.class);
        });
    }

    static class CapturingApprovalGateway implements ApprovalGateway {

        @Override
        public void submit(ApprovalRequest request) {
        }

        @Override
        public ResumeCommand toResumeCommand(String runId, ResumeCommand decision) {
            return ResumeCommand.approval(ApprovalDecision.APPROVED, decision.payload());
        }
    }

}
