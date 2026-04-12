package org.dw.ai.orchestration.liteflow;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.annotation.AgentToolParam;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentChildDispatchResult;
import org.dw.ai.api.model.AgentChildExecutionRequest;
import org.dw.ai.api.model.AgentMessage;
import org.dw.ai.api.model.AgentMessageRole;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentRunStatus;
import org.dw.ai.api.model.AgentRunTreeView;
import org.dw.ai.api.model.AgentRunView;
import org.dw.ai.api.model.AgentToolApprovalMode;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.port.ApprovalGateway;
import org.dw.ai.api.port.ChildAgentExecutor;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.StreamingModelGateway;
import org.dw.ai.orchestration.liteflow.AbstractAgentNodeComponent;
import org.dw.ai.orchestration.liteflow.AgentFlowContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;

import com.yomahub.liteflow.annotation.LiteflowComponent;

import quick.start.boot.core.attribute.AttributeKey;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/multi-level-tool-approval-phase-cb-flow.el.xml",
        "liteflow.print-banner=false",
        "liteflow.print-execution-log=false",
        "spring.main.web-application-type=none",
        "quick.ai.approval.web.enabled=false",
        "spring.autoconfigure.exclude=org.redisson.spring.starter.RedissonAutoConfigurationV2,"
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.sql.init.SqlInitializationAutoConfiguration"
})
class LiteflowMultiLevelToolApprovalIntegrationTest {

    private static final AttributeKey<String> CHILD_OUTPUT =
            AttributeKey.valueOf("test.phaseCb.toolApproval.childOutput", String.class);

    private static final AttributeKey<String> GRANDCHILD_OUTPUT =
            AttributeKey.valueOf("test.phaseCb.toolApproval.grandchildOutput", String.class);

    private static final String ROOT_MAIN = "phase-cb-tool-approval-main";
    private static final String CHILD_FLOW = "phase-cb-tool-approval-child";
    private static final String GRANDCHILD_FLOW = "phase-cb-tool-approval-grandchild";
    private static final String FAIL_AFTER_TOOL_APPROVAL_ATTR = "test.phaseCb.toolApproval.failAfterApproval";
    private static final String SCENARIO_ATTR = "test.phaseCb.toolApproval.scenario";
    private static final String SCENARIO_APPROVED = "tool approval success";
    private static final String SCENARIO_REJECTED = "tool approval rejected";
    private static final String SCENARIO_FAIL_LATER = "tool approval fail-later";

    @Autowired
    private AgentGateway agentGateway;

    @Autowired
    private CountingApprovalGateway approvalGateway;

    @Test
    void shouldResumeGrandchildToolApprovalAndCompleteParent() {
        AgentResponse started = startRoot(ROOT_MAIN, SCENARIO_APPROVED);
        assertThat(started.status()).isEqualTo(AgentRunStatus.WAITING_CHILD);

        AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
        String childRunId = findRunIdByWorkflow(tree, CHILD_FLOW);
        String grandchildRunId = findRunIdByWorkflow(tree, GRANDCHILD_FLOW);

        AgentRunView grandchildRun = this.agentGateway.getRun(grandchildRunId);
        assertThat(grandchildRun.status()).isEqualTo(AgentRunStatus.WAITING_APPROVAL);
        assertThat(grandchildRun.pendingApproval()).isNotNull();

        assertThatThrownBy(() -> this.agentGateway.resume(
                        started.runId(),
                        ResumeCommand.manual(Map.of("source", "parent-resume"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(grandchildRunId);
        assertThatThrownBy(() -> this.agentGateway.resume(
                        childRunId,
                        ResumeCommand.manual(Map.of("source", "child-resume"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(grandchildRunId);

        AgentResponse resumedGrandchild = this.agentGateway.resume(
                grandchildRunId,
                ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "tool-approval")));
        assertThat(resumedGrandchild.status()).isEqualTo(AgentRunStatus.COMPLETED);

        AgentRunView childRun = this.agentGateway.getRun(childRunId);
        assertThat(childRun.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(childRun.outputText()).isEqualTo("child-after-grandchild-tool-approved");

        AgentRunView rootRun = this.agentGateway.getRun(started.runId());
        assertThat(rootRun.status()).isEqualTo(AgentRunStatus.COMPLETED);
        assertThat(rootRun.outputText()).isEqualTo("parent-after-child-after-grandchild-tool-approved");
    }

    @Test
    void shouldFailRootWhenGrandchildToolApprovalRejects() {
        AgentResponse started = startRoot(ROOT_MAIN, SCENARIO_REJECTED);
        AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
        String childRunId = findRunIdByWorkflow(tree, CHILD_FLOW);
        String grandchildRunId = findRunIdByWorkflow(tree, GRANDCHILD_FLOW);

        AgentRunView grandchildRun = this.agentGateway.getRun(grandchildRunId);

        AgentResponse resumedGrandchild = this.agentGateway.resume(
                grandchildRunId,
                ResumeCommand.approval(ApprovalDecision.REJECTED, Map.of("source", "tool-approval")));
        assertThat(resumedGrandchild.status()).isEqualTo(AgentRunStatus.FAILED);
        assertThat(resumedGrandchild.errorMessage()).contains("tool approval rejected");

        AgentRunView childRun = this.agentGateway.getRun(childRunId);
        assertThat(childRun.status()).isEqualTo(AgentRunStatus.FAILED);

        AgentRunView rootRun = this.agentGateway.getRun(started.runId());
        assertThat(rootRun.status()).isEqualTo(AgentRunStatus.FAILED);
    }

    @Test
    void shouldFailRootWhenToolApprovalApprovedButExecutionFailsLater() {
        AgentResponse started = startRoot(ROOT_MAIN, SCENARIO_FAIL_LATER);
        AgentRunTreeView tree = this.agentGateway.getRunTree(started.runId());
        String childRunId = findRunIdByWorkflow(tree, CHILD_FLOW);
        String grandchildRunId = findRunIdByWorkflow(tree, GRANDCHILD_FLOW);

        AgentResponse resumedGrandchild = this.agentGateway.resume(
                grandchildRunId,
                ResumeCommand.approval(ApprovalDecision.APPROVED, Map.of("source", "tool-approval")));
        assertThat(resumedGrandchild.status()).isEqualTo(AgentRunStatus.FAILED);
        assertThat(resumedGrandchild.errorMessage()).contains("tool result failure");

        AgentRunView childRun = this.agentGateway.getRun(childRunId);
        assertThat(childRun.status()).isEqualTo(AgentRunStatus.FAILED);

        AgentRunView rootRun = this.agentGateway.getRun(started.runId());
        assertThat(rootRun.status()).isEqualTo(AgentRunStatus.FAILED);
    }

    private AgentResponse startRoot(String workflow, String input) {
        return this.agentGateway.start(new AgentRequest(workflow, "u1", "s1", input));
    }

    private static String findRunIdByWorkflow(AgentRunTreeView tree, String workflowId) {
        return tree.runs().stream()
                .filter(run -> workflowId.equals(run.workflowId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("未能找到 workflow: " + workflowId))
                .runId();
    }

    private static Map<String, Object> scenarioAttributes(String input) {
        if (input == null || input.isBlank()) {
            return Map.of();
        }
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put(SCENARIO_ATTR, input);
        if (input.contains("fail-later")) {
            attributes.put(FAIL_AFTER_TOOL_APPROVAL_ATTR, Boolean.TRUE);
        }
        return Map.copyOf(attributes);
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowMultiLevelToolApprovalIntegrationTest.class)
    @Import({
            PhaseCbParentDispatchChildCmp.class,
            PhaseCbParentAfterCmp.class,
            PhaseCbChildDispatchGrandchildCmp.class,
            PhaseCbChildAfterCmp.class,
            PhaseCbGrandchildToolPromptCmp.class,
            PhaseCbGrandchildToolResultCmp.class,
            PhaseCbToolApprovalTools.class
    })
    static class TestApplication {

        @Bean
        ToolApprovalModelGateway modelGateway() {
            return new ToolApprovalModelGateway();
        }

        @Bean
        CountingApprovalGateway countingApprovalGateway() {
            return new CountingApprovalGateway();
        }

        @Bean
        ApprovalGateway approvalGateway(CountingApprovalGateway countingApprovalGateway) {
            return countingApprovalGateway;
        }
    }

    @LiteflowComponent("phaseCbParentDispatchChildCmp")
    static class PhaseCbParentDispatchChildCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest(
                            CHILD_FLOW,
                            "dispatch tool approval child",
                            "tool-worker",
                            scenarioAttributes(flowContext.getState().getInputText())));
            flowContext.getState().putAttribute(CHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }
    }

    @LiteflowComponent("phaseCbParentAfterCmp")
    static class PhaseCbParentAfterCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String childOutput = flowContext.getState().getAttribute(CHILD_OUTPUT);
            String finalOutput = "parent-after-" + (childOutput == null ? "child" : childOutput);
            flowContext.getState().updateOutputText(finalOutput);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, finalOutput));
        }
    }

    @LiteflowComponent("phaseCbChildDispatchGrandchildCmp")
    static class PhaseCbChildDispatchGrandchildCmp extends AbstractAgentNodeComponent {

        @Autowired
        private ChildAgentExecutor childAgentExecutor;

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            AgentChildDispatchResult dispatchResult = this.childAgentExecutor.execute(
                    flowContext.getState(),
                    new AgentChildExecutionRequest(
                            GRANDCHILD_FLOW,
                            "dispatch tool approval grandchild",
                            "tool-specialist",
                            copyGrandchildAttributes(flowContext)));
            flowContext.getState().putAttribute(GRANDCHILD_OUTPUT, dispatchResult.childResponse().outputText());
        }

        private Map<String, Object> copyGrandchildAttributes(AgentFlowContext flowContext) {
            Map<String, Object> original = flowContext.getState()
                    .getAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES);
            if (original == null || original.isEmpty()) {
                return Map.of();
            }
            return Map.copyOf(original);
        }
    }

    @LiteflowComponent("phaseCbChildAfterCmp")
    static class PhaseCbChildAfterCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String grandchildOutput = flowContext.getState().getAttribute(GRANDCHILD_OUTPUT);
            String childOutput = "child-after-" + (grandchildOutput == null ? "grandchild" : grandchildOutput);
            flowContext.getState().updateOutputText(childOutput);
            flowContext.getState().appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, childOutput));
        }
    }

    @LiteflowComponent("phaseCbGrandchildToolPromptCmp")
    static class PhaseCbGrandchildToolPromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT,
                    "请调用 phaseCbApprovalTool 并在获取工具结果后继续执行。");
        }
    }

    @LiteflowComponent("phaseCbGrandchildToolResultCmp")
    static class PhaseCbGrandchildToolResultCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            var state = flowContext.getState();
            boolean failAfterApproval = Optional.ofNullable(state.getAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES))
                    .map(attrs -> Boolean.TRUE.equals(attrs.get(FAIL_AFTER_TOOL_APPROVAL_ATTR)))
                    .orElse(false);
            if (failAfterApproval) {
                throw new IllegalStateException("tool result failure");
            }
            String scenario = Optional.ofNullable(state.getAttribute(AgentStateAttributeKeys.REQUEST_ATTRIBUTES))
                    .map(attrs -> attrs.get(SCENARIO_ATTR))
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .orElse(null);
            if (SCENARIO_REJECTED.equals(scenario)) {
                throw new IllegalStateException("tool approval rejected");
            }
            String output = "grandchild-tool-approved";
            state.updateOutputText(output);
            state.appendMessage(new AgentMessage(AgentMessageRole.ASSISTANT, output));
        }
    }

    @Component
    static class PhaseCbToolApprovalTools {

        @AgentTool(name = "phaseCbApprovalTool",
                description = "多层 tool approval 的测试工具",
                approvalMode = AgentToolApprovalMode.REQUIRED)
        public ToolEchoResult run(@AgentToolParam(description = "工具提示文本") ToolEchoRequest request) {
            return new ToolEchoResult("tool:" + request.message());
        }
    }

    record ToolEchoRequest(@AgentToolParam(description = "工具消息") String message) {
    }

    record ToolEchoResult(String value) {
    }

    static class ToolApprovalModelGateway implements ModelGateway, StreamingModelGateway {

        static final String TOOL_CALL_ID = "phaseCbToolCall";

        @Override
        public AgentModelChatResponse chat(AgentModelChatRequest request) {
            boolean hasToolResult = request.messages().stream()
                    .anyMatch(message -> message.role() == AgentMessageRole.TOOL);
            if (!hasToolResult) {
                return new AgentModelChatResponse("",
                        List.of(new AgentToolCallRequest(
                                TOOL_CALL_ID,
                                "phaseCbApprovalTool",
                                "{\"message\":\"tool approval\"}")),
                        null,
                        null);
            }
            return new AgentModelChatResponse("grandchild-tool-approved", List.of(), null, null);
        }

        @Override
        public void streamChat(AgentModelChatRequest request, ModelStreamSink sink) {
            if (sink == null) {
                return;
            }
            try {
                AgentModelChatResponse response = chat(request);
                long seq = 1L;
                if (response != null && response.toolCalls() != null) {
                    for (AgentToolCallRequest toolCall : response.toolCalls()) {
                        if (toolCall == null) {
                            continue;
                        }
                        String toolCallId = toolCall.id();
                        sink.onEvent(new ModelStreamEvent(
                                ModelStreamEventType.TOOL_CALL_STARTED,
                                ModelStreamPayloadType.TOOL_CALL_DELTA,
                                Map.of("toolCallId", toolCallId),
                                seq++));
                        sink.onEvent(new ModelStreamEvent(
                                ModelStreamEventType.TOOL_CALL_NAME_DELTA,
                                ModelStreamPayloadType.TOOL_CALL_DELTA,
                                Map.of("toolCallId", toolCallId, "toolName", toolCall.toolName()),
                                seq++));
                        sink.onEvent(new ModelStreamEvent(
                                ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                                ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                                Map.of("toolCallId", toolCallId, "fragment", toolCall.argumentsJson()),
                                seq++));
                    }
                }
                if (response != null && response.text() != null && !response.text().isEmpty()) {
                    sink.onEvent(new ModelStreamEvent(
                            ModelStreamEventType.TEXT_DELTA,
                            ModelStreamPayloadType.TEXT_DELTA,
                            response.text(),
                            seq));
                }
                sink.onComplete();
            }
            catch (Throwable throwable) {
                sink.onError(throwable);
            }
        }

        @Override
        public float[] embed(String text) {
            return new float[] {1.0f};
        }
    }

    static class CountingApprovalGateway implements ApprovalGateway {

        private final AtomicInteger submittedCount = new AtomicInteger();

        @Override
        public void submit(ApprovalRequest request) {
            this.submittedCount.incrementAndGet();
        }

        @Override
        public ResumeCommand toResumeCommand(String runId, ResumeCommand decision) {
            return decision;
        }

        int submittedCount() {
            return this.submittedCount.get();
        }
    }
}
