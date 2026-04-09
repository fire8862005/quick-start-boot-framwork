package org.dw.ai.core.runtime;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.ai.api.constant.AgentStateAttributeKeys;
import org.dw.ai.api.model.AgentExecutionOptions;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentStreamPayloadType;
import org.dw.ai.api.model.AgentState;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.model.AgentToolCallRequest;
import org.dw.ai.api.model.AgentToolCallResult;
import org.dw.ai.api.model.AgentToolDescriptor;
import org.dw.ai.api.model.AgentToolApprovalMode;
import org.dw.ai.api.model.AgentToolExecutionContext;
import org.dw.ai.api.model.AgentToolRiskLevel;
import org.dw.ai.api.model.ModelStreamEvent;
import org.dw.ai.api.model.ModelStreamEventType;
import org.dw.ai.api.model.ModelStreamPayloadType;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.api.port.AgentStreamPublisher;
import org.dw.ai.api.port.StreamingModelGateway;
import org.dw.ai.core.tool.AgentToolRegistry;
import org.dw.ai.core.tool.ToolInvocationHandler;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证工具循环达到上限时会显式失败，而不是静默返回空结果。
 */
class AgentToolLoopServiceTest {

    @Test
    void shouldUpdateFinalTextFromStreamAndPublishEvents() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        when(registry.descriptors()).thenReturn(List.of());
        doAnswer(invocation -> {
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", "he"),
                    1L));
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", "llo"),
                    2L));
            sink.onComplete();
            return null;
        }).when(modelGateway).streamChat(any(), any());

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(1, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", null);
        state.moveToNode("agentToolLoopCmp");
        state.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-1");
        state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, "agent-parent");
        state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "agent-root");

        service.execute(state);

        assertThat(state.getOutputText()).isEqualTo("hello");
        ArgumentCaptor<AgentStreamEvent> captor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(agentStreamPublisher, atLeastOnce()).publish(captor.capture());
        assertThat(captor.getAllValues().stream().anyMatch(event -> event.eventType() == AgentStreamEventType.MODEL_TEXT_DELTA))
                .isTrue();
        assertThat(captor.getAllValues().stream().findFirst())
                .get()
                .satisfies(event -> {
                    assertThat(event.agentId()).isEqualTo("agent-1");
                    assertThat(event.parentAgentId()).isEqualTo("agent-parent");
                    assertThat(event.rootAgentId()).isEqualTo("agent-root");
                });
    }

    @Test
    void shouldPublishUsageEventsFromModelStream() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        when(registry.descriptors()).thenReturn(List.of());
        doAnswer(invocation -> {
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.USAGE_UPDATED,
                    ModelStreamPayloadType.USAGE,
                    Map.of("promptTokens", 12, "completionTokens", 34),
                    1L));
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", "hello"),
                    2L));
            sink.onComplete();
            return null;
        }).when(modelGateway).streamChat(any(), any());

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(1, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-usage", "wf-usage", "u1", "s1", null);
        state.moveToNode("agentToolLoopCmp");

        service.execute(state);

        ArgumentCaptor<AgentStreamEvent> captor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(agentStreamPublisher, atLeastOnce()).publish(captor.capture());
        AgentStreamEvent usageEvent = captor.getAllValues().stream()
                .filter(event -> event.eventType() == AgentStreamEventType.MODEL_USAGE_UPDATED)
                .findFirst()
                .orElseThrow();
        assertThat(usageEvent.payloadType()).isEqualTo(AgentStreamPayloadType.USAGE);
        assertThat(usageEvent.payload()).isEqualTo(Map.of("promptTokens", 12, "completionTokens", 34));
    }

    @Test
    void shouldFallbackRootAgentIdToAgentIdWhenOnlyAgentIdExplicitPresent() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        when(registry.descriptors()).thenReturn(List.of());
        doAnswer(invocation -> {
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", "hi"),
                    1L));
            sink.onComplete();
            return null;
        }).when(modelGateway).streamChat(any(), any());

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(1, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", null);
        state.moveToNode("agentToolLoopCmp");
        state.putAttribute(AgentStateAttributeKeys.AGENT_ID, "agent-explicit");

        service.execute(state);

        ArgumentCaptor<AgentStreamEvent> captor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(agentStreamPublisher, atLeastOnce()).publish(captor.capture());
        AgentStreamEvent first = captor.getAllValues().stream().findFirst().orElseThrow();
        assertThat(first.agentId()).isEqualTo("agent-explicit");
        assertThat(first.parentAgentId()).isNull();
        assertThat(first.rootAgentId()).isEqualTo("agent-explicit");
    }

    @Test
    void shouldNotWipeExplicitParentAndRootWhenAgentIdMissing() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        when(registry.descriptors()).thenReturn(List.of());
        doAnswer(invocation -> {
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", "ok"),
                    1L));
            sink.onComplete();
            return null;
        }).when(modelGateway).streamChat(any(), any());

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(1, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-1", "wf-1", "u1", "s1", null);
        state.moveToNode("agentToolLoopCmp");
        // 不写入 AGENT_ID，但显式写入 parent/root，验证兜底 agentId 时不会擦除显式字段
        state.putAttribute(AgentStateAttributeKeys.PARENT_AGENT_ID, "parent-1");
        state.putAttribute(AgentStateAttributeKeys.ROOT_AGENT_ID, "root-1");

        service.execute(state);

        ArgumentCaptor<AgentStreamEvent> captor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(agentStreamPublisher, atLeastOnce()).publish(captor.capture());
        AgentStreamEvent first = captor.getAllValues().stream().findFirst().orElseThrow();
        assertThat(first.agentId()).isEqualTo("agent:run-1:root");
        assertThat(first.parentAgentId()).isEqualTo("parent-1");
        assertThat(first.rootAgentId()).isEqualTo("root-1");
    }

    @Test
    void shouldNotAbortWhenStreamPublisherThrows() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        when(registry.descriptors()).thenReturn(List.of());
        doThrow(new RuntimeException("publisher boom")).when(agentStreamPublisher).publish(any());
        doAnswer(invocation -> {
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", "hello"),
                    1L));
            sink.onComplete();
            return null;
        }).when(modelGateway).streamChat(any(), any());

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(1, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-pub", "wf-pub", "u", "s", null);
        state.moveToNode("agentToolLoopCmp");

        service.execute(state);

        assertThat(state.getOutputText()).isEqualTo("hello");
        verify(modelGateway, times(1)).streamChat(any(), any());
    }

    @Test
    void shouldFailWhenModelStreamDoesNotCompleteAndNoError() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        when(registry.descriptors()).thenReturn(List.of());
        doAnswer(invocation -> {
            // 故意不调用 onComplete / onError，模拟实现漏洞。
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", "hi"),
                    1L));
            return null;
        }).when(modelGateway).streamChat(any(), any());

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(1, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-incomplete", "wf", "u", "s", null);
        state.moveToNode("agentToolLoopCmp");

        assertThatThrownBy(() -> service.execute(state))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("模型流未正常完成");
    }

    @Test
    void shouldSynthesizeToolCallCompletedWhenMissingInStream() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        AgentToolDescriptor toolDescriptor = new AgentToolDescriptor(
                "echoTool",
                "测试工具",
                "{}",
                false,
                "test",
                AgentToolRiskLevel.LOW,
                0,
                false,
                AgentToolApprovalMode.NONE,
                null);
        when(registry.descriptors()).thenReturn(List.of(toolDescriptor));
        when(registry.getDescriptor("echoTool")).thenReturn(toolDescriptor);

        AtomicInteger chatCalls = new AtomicInteger();
        doAnswer(invocation -> {
            int idx = chatCalls.incrementAndGet();
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            if (idx == 1) {
                // 第一次：只发 started/name/args，不发 completed，依赖 onComplete 兜底补齐。
                sink.onEvent(new ModelStreamEvent(
                        ModelStreamEventType.TOOL_CALL_STARTED,
                        ModelStreamPayloadType.TOOL_CALL_DELTA,
                        Map.of("toolCallId", "tc-missing"),
                        1L));
                sink.onEvent(new ModelStreamEvent(
                        ModelStreamEventType.TOOL_CALL_NAME_DELTA,
                        ModelStreamPayloadType.TOOL_CALL_DELTA,
                        Map.of("toolCallId", "tc-missing", "toolName", "echoTool"),
                        2L));
                sink.onEvent(new ModelStreamEvent(
                        ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                        ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                        Map.of("toolCallId", "tc-missing", "fragment", "{}"),
                        3L));
                sink.onComplete();
                return null;
            }
            // 第二次：模型返回最终文本
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", "done"),
                    1L));
            sink.onComplete();
            return null;
        }).when(modelGateway).streamChat(any(), any());

        when(toolInvocationHandler.execute(any(), any(), any(), any())).thenReturn(
                new AgentToolCallResult("tc-missing", "echoTool", "{\"ok\":true}", true, null));

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(2, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-fallback", "wf", "u", "s", null);
        state.moveToNode("agentToolLoopCmp");

        service.execute(state);

        assertThat(state.getOutputText()).isEqualTo("done");
        verify(toolInvocationHandler, times(1)).execute(any(), any(), any(), any());
        verify(modelGateway, times(2)).streamChat(any(), any());
    }

    @Test
    void shouldReturnDirectWhenToolDescriptorMarksReturnDirect() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        AgentToolDescriptor directDescriptor = new AgentToolDescriptor(
                "directTool",
                "直接返回工具",
                "{}",
                true,
                "test",
                AgentToolRiskLevel.LOW,
                0,
                false,
                AgentToolApprovalMode.NONE,
                null);
        doAnswer(invocation -> {
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TOOL_CALL_STARTED,
                    ModelStreamPayloadType.TOOL_CALL_DELTA,
                    Map.of("toolCallId", "tc-2"),
                    1L));
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TOOL_CALL_NAME_DELTA,
                    ModelStreamPayloadType.TOOL_CALL_DELTA,
                    Map.of("toolCallId", "tc-2", "toolName", "directTool"),
                    2L));
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                    ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                    Map.of("toolCallId", "tc-2", "fragment", "{}"),
                    3L));
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TOOL_CALL_COMPLETED,
                    ModelStreamPayloadType.TOOL_CALL_DELTA,
                    Map.of("toolCallId", "tc-2"),
                    4L));
            sink.onComplete();
            return null;
        }).when(modelGateway).streamChat(any(), any());
        when(registry.descriptors()).thenReturn(List.of(directDescriptor));
        when(registry.getDescriptor("directTool")).thenReturn(directDescriptor);
        when(toolInvocationHandler.execute(any(), any(), any(), any())).thenReturn(
                new AgentToolCallResult("tc-2", "directTool", "{\"value\":\"ok\"}", true, null));

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(2, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-2", "wf-2", "u2", "s2", null);
        state.moveToNode("agentToolLoopCmp");

        service.execute(state);

        assertThat(state.getOutputText()).isEqualTo("{\"value\":\"ok\"}");
        assertThat(state.getToolLoopIteration()).isZero();
        ArgumentCaptor<AgentStreamEvent> captor = ArgumentCaptor.forClass(AgentStreamEvent.class);
        verify(agentStreamPublisher, atLeastOnce()).publish(captor.capture());
        verify(modelGateway, times(1)).streamChat(any(), any());
    }

    @Test
    void shouldResumeFromPendingToolCallsBeforeInvokingModelAgain() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        AgentToolCallRequest toolCall = new AgentToolCallRequest("tc-3", "echoTool", "{}");
        doAnswer(invocation -> {
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TEXT_DELTA,
                    ModelStreamPayloadType.TEXT_DELTA,
                    Map.of("text", "tool resumed"),
                    1L));
            sink.onComplete();
            return null;
        }).when(modelGateway).streamChat(any(), any());
        when(registry.descriptors()).thenReturn(List.of());
        when(toolInvocationHandler.execute(any(), any(), any(), any())).thenReturn(
                new AgentToolCallResult("tc-3", "echoTool", "{\"ok\":true}", true, null));

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(2, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-3", "wf-3", "u3", "s3", null);
        state.moveToNode("agentToolLoopCmp");
        state.updateToolLoopIteration(1);
        state.replacePendingToolCalls(List.of(toolCall));

        service.execute(state);

        org.mockito.InOrder inOrder = inOrder(toolInvocationHandler, modelGateway);
        inOrder.verify(toolInvocationHandler).execute(any(), any(), any(), any());
        inOrder.verify(modelGateway).streamChat(any(), any());
        assertThat(state.getOutputText()).isEqualTo("tool resumed");
    }

    @Test
    void shouldFailWhenToolLoopExceedsMaxIterations() {
        StreamingModelGateway modelGateway = mock(StreamingModelGateway.class);
        AgentToolRegistry registry = mock(AgentToolRegistry.class);
        AgentObserver observer = mock(AgentObserver.class);
        AgentRuntimeService runtimeService = mock(AgentRuntimeService.class);
        ToolInvocationHandler toolInvocationHandler = mock(ToolInvocationHandler.class);
        AgentStreamPublisher agentStreamPublisher = mock(AgentStreamPublisher.class);

        AtomicInteger calls = new AtomicInteger();
        doAnswer(invocation -> {
            int idx = calls.incrementAndGet();
            org.dw.ai.api.port.ModelStreamSink sink = invocation.getArgument(1);
            String toolCallId = "tc-" + idx;
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TOOL_CALL_STARTED,
                    ModelStreamPayloadType.TOOL_CALL_DELTA,
                    Map.of("toolCallId", toolCallId),
                    1L));
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TOOL_CALL_NAME_DELTA,
                    ModelStreamPayloadType.TOOL_CALL_DELTA,
                    Map.of("toolCallId", toolCallId, "toolName", "echoTool"),
                    2L));
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TOOL_CALL_ARGUMENTS_DELTA,
                    ModelStreamPayloadType.STRUCTURED_JSON_DELTA,
                    Map.of("toolCallId", toolCallId, "fragment", "{}"),
                    3L));
            sink.onEvent(new ModelStreamEvent(
                    ModelStreamEventType.TOOL_CALL_COMPLETED,
                    ModelStreamPayloadType.TOOL_CALL_DELTA,
                    Map.of("toolCallId", toolCallId),
                    4L));
            sink.onComplete();
            return null;
        }).when(modelGateway).streamChat(any(), any());

        when(registry.descriptors()).thenReturn(List.of(new AgentToolDescriptor(
                "echoTool",
                "测试工具",
                "{}",
                false,
                "test",
                AgentToolRiskLevel.LOW,
                0,
                false,
                AgentToolApprovalMode.NONE,
                null)));
        when(toolInvocationHandler.execute(any(), any(), any(), any())).thenReturn(
                new AgentToolCallResult("tc-1", "echoTool", "{\"ok\":true}", true, null));

        AgentToolLoopService service = new AgentToolLoopService(
                modelGateway,
                agentStreamPublisher,
                registry,
                observer,
                new AgentExecutionOptions(1, 5),
                runtimeService,
                toolInvocationHandler);
        AgentState state = new AgentState();
        state.bindRunContext("run-4", "wf-4", "u4", "s4", null);
        state.moveToNode("agentToolLoopCmp");

        assertThatThrownBy(() -> service.execute(state))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("工具循环达到最大迭代次数");
    }

}
