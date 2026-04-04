package org.dw.ai.web.controller;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.UUID;

import jakarta.validation.Valid;
import org.dw.ai.api.gateway.AgentGateway;
import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.model.AgentRequest;
import org.dw.ai.api.model.AgentResponse;
import org.dw.ai.api.port.AgentObserver;
import org.dw.ai.core.observer.CompositeAgentObserver;
import org.dw.ai.web.config.QuickAiWebProperties;
import org.dw.ai.web.dto.AgentRunRequest;
import org.dw.ai.web.dto.AgentSseEvent;
import org.dw.ai.web.dto.ResumeRunRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 标准 SSE 接口模板。
 */
@RestController
@RequestMapping("${quick.ai.web.base-path:/quick-ai/api}/runs")
public class QuickAiSseController {

    private final AgentGateway agentGateway;

    private final Executor quickAiWebSseExecutor;

    private final QuickAiWebProperties properties;

    private final AgentObserver agentObserver;

    public QuickAiSseController(AgentGateway agentGateway,
                                Executor quickAiWebSseExecutor,
                                QuickAiWebProperties properties,
                                AgentObserver agentObserver) {
        this.agentGateway = agentGateway;
        this.quickAiWebSseExecutor = quickAiWebSseExecutor;
        this.properties = properties;
        this.agentObserver = agentObserver;
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter startStream(@Valid @RequestBody AgentRunRequest request) {
        SseEmitter emitter = new SseEmitter(this.properties.getSse().getTimeoutMillis());
        String runId = UUID.randomUUID().toString().replace("-", "");
        this.quickAiWebSseExecutor.execute(() -> {
            AutoCloseable closeable = registerRunListener(runId, emitter);
            try {
                Map<String, Object> attributes = new LinkedHashMap<>();
                if (request.attributes() != null) {
                    attributes.putAll(request.attributes());
                }
                attributes.put("runId", runId);
                AgentResponse response = this.agentGateway.start(new AgentRequest(request.workflowId(), request.ownerId(),
                        request.sessionId(), request.input(), Map.copyOf(attributes)));
                if (response.outputText() != null && !response.outputText().isBlank()) {
                    emitter.send(SseEmitter.event().name("token").data(new AgentSseEvent("token", response.outputText())));
                }
                emitter.send(SseEmitter.event().name("final_message").data(new AgentSseEvent("final_message", response)));
                emitter.complete();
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

    @PostMapping(value = "/{runId}/resume/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter resumeStream(@PathVariable String runId, @Valid @RequestBody ResumeRunRequest request) {
        SseEmitter emitter = new SseEmitter(this.properties.getSse().getTimeoutMillis());
        this.quickAiWebSseExecutor.execute(() -> {
            AutoCloseable closeable = registerRunListener(runId, emitter);
            try {
                AgentResponse response = this.agentGateway.resume(runId, request.toCommand());
                if (response.outputText() != null && !response.outputText().isBlank()) {
                    emitter.send(SseEmitter.event().name("token").data(new AgentSseEvent("token", response.outputText())));
                }
                emitter.send(SseEmitter.event().name("final_message").data(new AgentSseEvent("final_message", response)));
                emitter.complete();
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

    private AutoCloseable registerRunListener(String runId, SseEmitter emitter) {
        if (!(this.agentObserver instanceof CompositeAgentObserver compositeAgentObserver)) {
            return () -> {
            };
        }
        return compositeAgentObserver.registerListener(event -> runId.equals(event.runId()), event -> {
            try {
                sendRuntimeEvent(emitter, event);
            }
            catch (IOException ignored) {
                // SSE 中间事件发送失败时不反向打断主链路。
            }
        });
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
            emitter.send(SseEmitter.event().name("error")
                    .data(new AgentSseEvent("error", Map.of("message", ex.getMessage()))));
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
