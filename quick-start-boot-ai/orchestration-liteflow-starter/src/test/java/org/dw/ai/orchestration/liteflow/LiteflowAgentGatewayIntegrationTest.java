package org.dw.ai.orchestration.liteflow;

import java.util.List;

import org.dw.ai.api.annotation.AgentMemoryPolicy;
import org.dw.ai.api.annotation.AgentTool;
import org.dw.ai.api.annotation.AgentToolParam;
import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentMemoryCandidate;
import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;
import org.dw.ai.api.model.ApprovalRequest;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.ApprovalDecision;
import org.dw.ai.api.model.ResumeCommand;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.port.AgentMemoryPolicyProvider;
import org.dw.ai.api.port.ModelGateway;
import org.dw.ai.api.port.ApprovalNotificationSender;
import org.dw.ai.api.port.ModelStreamSink;
import org.dw.ai.api.port.StreamingModelGateway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.yomahub.liteflow.annotation.LiteflowComponent;
import quick.start.boot.core.attribute.AttributeKey;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "liteflow.rule-source=classpath*:liteflow/test-flow.el.xml",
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
class LiteflowAgentGatewayIntegrationTest {

    private static final AttributeKey<String> TONE_DATA_KEY =
            AttributeKey.valueOf("test.tone", String.class);

    private static final AttributeKey<String> AUDIENCE_DATA_KEY =
            AttributeKey.valueOf("test.audience", String.class);

    @Autowired
    private AgentGateway agentGateway;

    @Autowired
    private CapturingApprovalNotificationSender approvalNotificationSender;

    @Test
    void shouldCompleteToolLoopChain() {
        AgentResponse response = this.agentGateway.start(new AgentRequest("tool-loop-test", "u1", "s1", "hello"));
        assertThat(response.status().getCode()).isEqualTo("COMPLETED");
        assertThat(response.outputText()).contains("已处理");
    }

    @Test
    void shouldInterruptAndResumeApprovalChain() {
        AgentResponse started = this.agentGateway.start(new AgentRequest("approval-test", "u2", "s2", "create todo"));
        assertThat(started.status().getCode()).isEqualTo("WAITING_APPROVAL");
        assertThat(started.approvalRequest()).isNotNull();
        assertThat(this.approvalNotificationSender.lastRequest()).isNotNull();
        assertThat(this.approvalNotificationSender.lastRequest().runId()).isEqualTo(started.runId());

        AgentResponse resumed = this.agentGateway.resume(started.runId(),
                ResumeCommand.approval(ApprovalDecision.APPROVED, java.util.Map.of()));
        assertThat(resumed.status().getCode()).isEqualTo("COMPLETED");
    }

    @Test
    void shouldSupportIfPattern() {
        AgentResponse direct = this.agentGateway.start(new AgentRequest("if-pattern-test", "u3", "s3", "普通问题"));
        assertThat(direct.status().getCode()).isEqualTo("COMPLETED");
        assertThat(direct.outputText()).contains("直接回复");

        AgentResponse tool = this.agentGateway.start(new AgentRequest("if-pattern-test", "u4", "s4", "现在几点了"));
        assertThat(tool.status().getCode()).isEqualTo("COMPLETED");
        assertThat(tool.outputText()).contains("已处理");
    }

    @Test
    void shouldSupportSwitchPattern() {
        AgentResponse time = this.agentGateway.start(new AgentRequest("switch-pattern-test", "u5", "s5", "查询时间"));
        assertThat(time.status().getCode()).isEqualTo("COMPLETED");
        assertThat(time.outputText()).contains("已处理");

        AgentResponse todo = this.agentGateway.start(new AgentRequest("switch-pattern-test", "u6", "s6", "创建待办"));
        assertThat(todo.status().getCode()).isEqualTo("COMPLETED");
        assertThat(todo.outputText()).contains("直接回复");
    }

    @Test
    void shouldSupportWhenPattern() {
        AgentResponse response = this.agentGateway.start(new AgentRequest("when-pattern-test", "u7", "s7", "并行准备"));
        assertThat(response.status().getCode()).isEqualTo("COMPLETED");
        assertThat(response.outputText()).contains("已处理");
    }

    @Test
    void shouldSupportSubchainPattern() {
        AgentResponse response = this.agentGateway.start(new AgentRequest("subchain-pattern-test", "u8", "s8", "子链路执行"));
        assertThat(response.status().getCode()).isEqualTo("COMPLETED");
        assertThat(response.outputText()).contains("已处理");
    }

    @SpringBootApplication(scanBasePackageClasses = LiteflowAgentGatewayIntegrationTest.class)
    @Import({
            ToolLoopPromptCmp.class,
            ApprovalPromptCmp.class,
            IfNeedToolCmp.class,
            DirectReplyCmp.class,
            IntentSwitchCmp.class,
            ParallelToneCmp.class,
            ParallelAudienceCmp.class,
            MergePromptCmp.class,
            SubchainPromptCmp.class,
            TestTools.class,
            TestMemoryPolicy.class
    })
    static class TestApplication {

        @Bean
        TestStreamingModelGateway modelGateway() {
            return new TestStreamingModelGateway();
        }

        @Bean
        CapturingApprovalNotificationSender capturingApprovalNotificationSender() {
            return new CapturingApprovalNotificationSender();
        }

    }

    @LiteflowComponent("toolLoopPromptCmp")
    static class ToolLoopPromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, "请在需要时调用 echoTool");
        }
    }

    @LiteflowComponent("approvalPromptCmp")
    static class ApprovalPromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, "审批通过后请调用 echoTool");
            flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_TITLE, "审批标题");
            flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_MESSAGE, "审批消息");
            flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_APPROVED_TARGET, "agentToolLoopCmp");
            flowContext.getState().putAttribute(AgentStateAttributeKeys.APPROVAL_REJECTED_TARGET, "agentFinalizeCmp");
        }
    }

    @LiteflowComponent("ifNeedToolCmp")
    static class IfNeedToolCmp extends AbstractAgentIfComponent {

        @Override
        protected boolean doProcessIf(AgentFlowContext flowContext) {
            String input = flowContext.getState().getInputText();
            return input != null && (input.contains("时间") || input.contains("几点"));
        }
    }

    @LiteflowComponent("directReplyCmp")
    static class DirectReplyCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().updateOutputText("这是 IF/SWITCH 路径下的直接回复。");
            flowContext.getState().appendMessage(new org.dw.ai.api.model.AgentMessage(
                    org.dw.ai.api.model.AgentMessageRole.ASSISTANT,
                    "这是 IF/SWITCH 路径下的直接回复。"));
        }
    }

    @LiteflowComponent("intentSwitchCmp")
    static class IntentSwitchCmp extends AbstractAgentSwitchComponent {

        @Override
        protected String doProcessSwitch(AgentFlowContext flowContext) {
            String input = flowContext.getState().getInputText();
            if (input != null && input.contains("时间")) {
                return "timeSubChain";
            }
            if (input != null && input.contains("待办")) {
                return "todoSubChain";
            }
            return "directReplySubChain";
        }
    }

    @LiteflowComponent("parallelToneCmp")
    static class ParallelToneCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.setData(TONE_DATA_KEY, "回答风格：简洁");
        }
    }

    @LiteflowComponent("parallelAudienceCmp")
    static class ParallelAudienceCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.setData(AUDIENCE_DATA_KEY, "面向 Spring Boot 开发者");
        }
    }

    @LiteflowComponent("mergePromptCmp")
    static class MergePromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            String tone = flowContext.getData(TONE_DATA_KEY);
            String audience = flowContext.getData(AUDIENCE_DATA_KEY);
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT,
                    (tone == null ? "" : tone + "\n") + (audience == null ? "" : audience));
        }
    }

    @LiteflowComponent("subchainPromptCmp")
    static class SubchainPromptCmp extends AbstractAgentNodeComponent {

        @Override
        protected void doProcess(AgentFlowContext flowContext) {
            flowContext.getState().putAttribute(AgentStateAttributeKeys.SYSTEM_PROMPT, "这是子链路样例提示词。");
        }
    }

    static class TestModelGateway implements ModelGateway {

        @Override
        public AgentModelChatResponse chat(AgentModelChatRequest request) {
            boolean hasToolResult = request.messages().stream().anyMatch(message -> message.role().getCode().equals("TOOL"));
            if (!hasToolResult) {
                return new AgentModelChatResponse("", List.of(new AgentToolCallRequest("tc-1", "echoTool",
                        "{\"message\":\"hello\"}")), null, null);
            }
            return new AgentModelChatResponse("已处理 hello", List.of(), null, null);
        }

        @Override
        public float[] embed(String text) {
            return new float[] {1.0f};
        }
    }

    /**
     * 测试侧只需要保证能驱动工具循环推进，因此用“同步结果 -> 流事件”的最小适配即可。
     * <p>
     * 这里不追求真实的逐 token 增量，只要事件序列满足状态机聚合约束即可。
     */
    static class TestStreamingModelGateway extends TestModelGateway implements StreamingModelGateway {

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
                                java.util.Map.of("toolCallId", toolCallId),
                                seq++));
                        sink.onEvent(new ModelStreamEvent(
                                ModelStreamEventType.TOOL_CALL_NAME_DELTA,
                                ModelStreamPayloadType.TOOL_CALL_DELTA,
                                java.util.Map.of("toolCallId", toolCallId, "toolName", toolCall.toolName()),
                                seq++));
                        sink.onEvent(new ModelStreamEvent(
                                ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                                ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                                java.util.Map.of("toolCallId", toolCallId, "fragment", toolCall.argumentsJson()),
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
    }

    @org.springframework.stereotype.Component
    static class TestTools {

        @AgentTool(name = "echoTool", description = "回显输入内容")
        public EchoResult echo(EchoRequest request) {
            return new EchoResult("tool:" + request.message());
        }
    }

    record EchoRequest(@AgentToolParam(description = "消息内容") String message) {
    }

    record EchoResult(String value) {
    }

    @org.springframework.stereotype.Component
    @AgentMemoryPolicy("test-memory-policy")
    static class TestMemoryPolicy implements AgentMemoryPolicyProvider {

        @Override
        public List<AgentMemoryCandidate> extract(org.dw.ai.api.model.AgentState state, ModelGateway modelGateway) {
            if (state.getInputText() != null && state.getInputText().contains("以后")) {
                return List.of(new AgentMemoryCandidate("用户偏好：" + state.getInputText(), "preference", 7));
            }
            return List.of();
        }
    }

    static class CapturingApprovalNotificationSender implements ApprovalNotificationSender {

        private volatile ApprovalRequest lastRequest;

        @Override
        public void send(ApprovalRequest request) {
            this.lastRequest = request;
        }

        ApprovalRequest lastRequest() {
            return this.lastRequest;
        }
    }

}
