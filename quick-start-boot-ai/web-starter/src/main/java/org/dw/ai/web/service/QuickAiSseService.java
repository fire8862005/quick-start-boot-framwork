package org.dw.ai.web.service;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.ai.api.constant.AgentRequestMetadataKeys;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.port.AgentEventSubscriptionRegistry;
import org.dw.ai.web.config.QuickAiWebProperties;
import org.dw.ai.web.dto.AgentRunRequest;
import org.dw.ai.web.dto.AgentSseEvent;
import org.dw.ai.web.dto.ResumeRunRequest;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * SSE 传输编排服务。
 * <p>
 * 这里统一收口 emitter 生命周期、异步执行、运行时事件订阅和 SSE 协议事件转换，
 * 让 Controller 只保留 HTTP 入口职责。
 */
public class QuickAiSseService {

    private final AgentGateway agentGateway;

    private final Executor quickAiWebSseExecutor;

    private final QuickAiWebProperties properties;

    private final AgentEventSubscriptionRegistry eventSubscriptionRegistry;

    public QuickAiSseService(AgentGateway agentGateway,
                             Executor quickAiWebSseExecutor,
                             QuickAiWebProperties properties,
                             AgentEventSubscriptionRegistry eventSubscriptionRegistry) {
        this.agentGateway = agentGateway;
        this.quickAiWebSseExecutor = quickAiWebSseExecutor;
        this.properties = properties;
        this.eventSubscriptionRegistry = eventSubscriptionRegistry;
    }

    public SseEmitter startStream(AgentRunRequest request) {
        SseEmitter emitter = newEmitter();
        String runId = UUID.randomUUID().toString().replace("-", "");
        this.quickAiWebSseExecutor.execute(() -> {
            AutoCloseable closeable = bindEmitterLifecycle(emitter, registerRunListener(runId, emitter));
            try {
                AgentResponse response = this.agentGateway.start(buildAgentRequest(request, runId));
                emitFinalResponse(emitter, response);
            }
            catch (Exception ex) {
                safeError(emitter, ex);
            }
            finally {
                closeQuietly(closeable);
            }
        });
        return emitter;
    }

    public SseEmitter resumeStream(String runId, ResumeRunRequest request) {
        SseEmitter emitter = newEmitter();
        this.quickAiWebSseExecutor.execute(() -> {
            AutoCloseable closeable = bindEmitterLifecycle(emitter, registerRunListener(runId, emitter));
            try {
                AgentResponse response = this.agentGateway.resume(runId, request.toCommand());
                emitFinalResponse(emitter, response);
            }
            catch (Exception ex) {
                safeError(emitter, ex);
            }
            finally {
                closeQuietly(closeable);
            }
        });
        return emitter;
    }

    protected SseEmitter newEmitter() {
        return new SseEmitter(this.properties.getSse().getTimeoutMillis());
    }

    private AgentRequest buildAgentRequest(AgentRunRequest request, String runId) {
        Map<String, Object> attributes = sanitizeRequestAttributes(request.attributes());
        attributes.put(AgentRequestMetadataKeys.INTERNAL_RUN_ID, runId);
        return new AgentRequest(request.workflowId(), request.ownerId(), request.sessionId(), request.input(), Map.copyOf(attributes));
    }

    private Map<String, Object> sanitizeRequestAttributes(Map<String, Object> inputAttributes) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        if (inputAttributes != null) {
            attributes.putAll(inputAttributes);
        }
        // 框架内部保留字段只允许由 Web 模板自己写入，避免外部伪造 runId。
        attributes.remove(AgentRequestMetadataKeys.INTERNAL_RUN_ID);
        return attributes;
    }

    private AutoCloseable registerRunListener(String runId, SseEmitter emitter) {
        return this.eventSubscriptionRegistry.registerListener(event -> runId.equals(event.runId()), event -> {
            try {
                sendRuntimeEvent(emitter, event);
            }
            catch (IOException ignored) {
                // SSE 中间事件发送失败时不反向打断主链路。
            }
        });
    }

    AutoCloseable bindEmitterLifecycle(SseEmitter emitter, AutoCloseable closeable) {
        AtomicBoolean closed = new AtomicBoolean(false);
        AutoCloseable guardedCloseable = () -> {
            if (closed.compareAndSet(false, true)) {
                closeQuietly(closeable);
            }
        };
        emitter.onCompletion(() -> closeQuietly(guardedCloseable));
        emitter.onTimeout(() -> closeQuietly(guardedCloseable));
        emitter.onError(ex -> closeQuietly(guardedCloseable));
        return guardedCloseable;
    }

    private void emitFinalResponse(SseEmitter emitter, AgentResponse response) throws IOException {
        if (response.outputText() != null && !response.outputText().isBlank()) {
            emitter.send(SseEmitter.event().name("token").data(new AgentSseEvent("token", response.outputText())));
        }
        emitter.send(SseEmitter.event().name("final_message").data(new AgentSseEvent("final_message", response)));
        emitter.complete();
    }

    private void sendRuntimeEvent(SseEmitter emitter, AgentEvent event) throws IOException {
        if ("agent.tool.started".equals(event.name())) {
            emitter.send(SseEmitter.event().name("tool_started").data(new AgentSseEvent("tool_started", event.attributes())));
            return;
        }
        if ("agent.tool.executed".equals(event.name())) {
            emitter.send(SseEmitter.event().name("tool_finished").data(new AgentSseEvent("tool_finished", event.attributes())));
        }
    }

    private void safeError(SseEmitter emitter, Exception ex) {
        try {
            String readableMessage = ex == null || ex.getMessage() == null || ex.getMessage().isBlank()
                    ? "未知异常"
                    : ex.getMessage();
            emitter.send(SseEmitter.event().name("error")
                    .data(new AgentSseEvent("error", Map.of("message", readableMessage))));
        }
        catch (IOException ignored) {
            // 忽略二次发送失败。
        }
        emitter.completeWithError(ex);
    }

    private void closeQuietly(AutoCloseable closeable) {
        try {
            closeable.close();
        }
        catch (Exception ignored) {
            // 忽略监听器关闭失败。
        }
    }

}
