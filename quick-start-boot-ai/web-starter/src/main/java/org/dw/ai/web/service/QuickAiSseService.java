package org.dw.ai.web.service;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dw.ai.api.constant.AgentRequestMetadataKeys;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.model.AgentStreamEvent;
import org.dw.ai.api.model.AgentStreamEventType;
import org.dw.ai.api.port.AgentStreamSubscriptionRegistry;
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

    private final AgentStreamSubscriptionRegistry eventSubscriptionRegistry;

    public QuickAiSseService(AgentGateway agentGateway,
                             Executor quickAiWebSseExecutor,
                             QuickAiWebProperties properties,
                             AgentStreamSubscriptionRegistry eventSubscriptionRegistry) {
        this.agentGateway = agentGateway;
        this.quickAiWebSseExecutor = quickAiWebSseExecutor;
        this.properties = properties;
        this.eventSubscriptionRegistry = eventSubscriptionRegistry;
    }

    public SseEmitter startStream(AgentRunRequest request) {
        SseEmitter emitter = newEmitter();
        String runId = UUID.randomUUID().toString().replace("-", "");
        this.quickAiWebSseExecutor.execute(() -> {
            AtomicBoolean finalMessageSent = new AtomicBoolean(false);
            AutoCloseable closeable = bindEmitterLifecycle(emitter, registerRunListener(runId, emitter, finalMessageSent));
            try {
                AgentResponse response = this.agentGateway.start(buildAgentRequest(request, runId));
                emitFallbackFinalResponseIfMissing(emitter, response, finalMessageSent);
            }
            catch (Exception ex) {
                safeError(emitter, ex);
            }
            finally {
                safeComplete(emitter);
                closeQuietly(closeable);
            }
        });
        return emitter;
    }

    public SseEmitter resumeStream(String runId, ResumeRunRequest request) {
        SseEmitter emitter = newEmitter();
        this.quickAiWebSseExecutor.execute(() -> {
            AtomicBoolean finalMessageSent = new AtomicBoolean(false);
            AutoCloseable closeable = bindEmitterLifecycle(emitter, registerRunListener(runId, emitter, finalMessageSent));
            try {
                AgentResponse response = this.agentGateway.resume(runId, request.toCommand());
                emitFallbackFinalResponseIfMissing(emitter, response, finalMessageSent);
            }
            catch (Exception ex) {
                safeError(emitter, ex);
            }
            finally {
                safeComplete(emitter);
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

    private AutoCloseable registerRunListener(String runId, SseEmitter emitter, AtomicBoolean finalMessageSent) {
        return this.eventSubscriptionRegistry.registerListener(event -> runId.equals(event.runId()), event -> {
            try {
                sendRuntimeEvent(emitter, event, finalMessageSent);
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

    private void emitFallbackFinalResponseIfMissing(SseEmitter emitter,
                                                    AgentResponse response,
                                                    AtomicBoolean finalMessageSent) throws IOException {
        /*
         * 统一流模式下，token 必须来自 MODEL_TEXT_DELTA。
         * 这里保留 start/resume 的最终摘要作为兜底 final_message，避免上游暂未发布 MESSAGE_COMPLETED 时前端无结果。
         */
        if (finalMessageSent != null && finalMessageSent.get()) {
            return;
        }
        emitter.send(SseEmitter.event().name("final_message").data(new AgentSseEvent("final_message", response)));
    }

    private void sendRuntimeEvent(SseEmitter emitter,
                                  AgentStreamEvent event,
                                  AtomicBoolean finalMessageSent) throws IOException {
        if (event == null || event.eventType() == null) {
            return;
        }
        if (event.eventType() == AgentStreamEventType.MODEL_TEXT_DELTA) {
            String delta = extractTextDelta(event.payload());
            if (delta != null && !delta.isBlank()) {
                emitter.send(SseEmitter.event().name("token").data(new AgentSseEvent("token", delta)));
            }
            return;
        }
        if (event.eventType() == AgentStreamEventType.MESSAGE_COMPLETED) {
            if (finalMessageSent != null) {
                finalMessageSent.set(true);
            }
            emitter.send(SseEmitter.event().name("final_message").data(new AgentSseEvent("final_message", event.payload())));
            return;
        }
        if (event.eventType() == AgentStreamEventType.TOOL_STARTED) {
            emitter.send(SseEmitter.event().name("tool_started").data(new AgentSseEvent("tool_started", event.payload())));
            return;
        }
        if (event.eventType() == AgentStreamEventType.TOOL_FINISHED || event.eventType() == AgentStreamEventType.TOOL_FAILED) {
            emitter.send(SseEmitter.event().name("tool_finished").data(new AgentSseEvent("tool_finished", event.payload())));
        }
    }

    private String extractTextDelta(Object payload) {
        if (payload == null) {
            return null;
        }
        if (payload instanceof String text) {
            return text;
        }
        if (payload instanceof Map<?, ?> map) {
            Object text = map.get("text");
            return text == null ? null : String.valueOf(text);
        }
        return null;
    }

    private void safeComplete(SseEmitter emitter) {
        try {
            emitter.complete();
        }
        catch (Exception ignored) {
            // 忽略重复完成或下游连接已断开的场景。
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
