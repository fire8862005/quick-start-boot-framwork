package org.dw.ai.observability;

import java.util.Map;

import io.micrometer.core.instrument.MeterRegistry;

import org.dw.ai.api.model.AgentEvent;
import org.dw.ai.api.port.AgentEventListener;

/**
 * 默认指标观察器。
 */
public class AgentMetricsObserver implements AgentEventListener {

    private final MeterRegistry meterRegistry;

    public AgentMetricsObserver(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void onEvent(AgentEvent event) {
        Map<String, Object> attributes = event.attributes() == null ? Map.of() : event.attributes();
        String nodeId = event.nodeId() == null ? "none" : event.nodeId();
        this.meterRegistry.counter(event.name(), "workflow", event.workflowId(), "node", nodeId).increment();
        if ("agent.run.status".equals(event.name())) {
            String status = String.valueOf(attributes.getOrDefault("status", "UNKNOWN"));
            this.meterRegistry.counter("agent.run.status.total", "workflow", event.workflowId(), "status", status).increment();
        }
        if ("agent.tool.executed".equals(event.name())) {
            String toolName = String.valueOf(attributes.getOrDefault("toolName", "unknown"));
            String success = String.valueOf(attributes.getOrDefault("success", false));
            this.meterRegistry.counter("agent.tool.execution.total", "workflow", event.workflowId(), "tool", toolName,
                    "success", success).increment();
        }
        if ("agent.memory.hit".equals(event.name())) {
            String hitCount = String.valueOf(attributes.getOrDefault("hitCount", 0));
            this.meterRegistry.counter("agent.memory.hit.total", "workflow", event.workflowId(), "hitCount", hitCount).increment();
        }
    }

}
