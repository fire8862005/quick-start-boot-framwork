package org.dw.reliablemessage.observability;

import java.util.LinkedHashMap;
import java.util.Map;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import io.opentelemetry.context.propagation.TextMapGetter;
import io.opentelemetry.context.propagation.TextMapPropagator;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;

import org.dw.reliablemessage.api.observability.ReliableMessageTraceContextBridge;

/**
 * 基于 Micrometer Tracing 的 trace 上下文桥接实现。
 * <p>
 * 虽然底层默认走 OTel bridge，但这里直接依赖 Spring Boot 实际装配的
 * {@link Tracer} / {@link Propagator}，避免 GlobalOpenTelemetry 与业务运行时
 * 不是同一个实例时，traceparent 注入为空的问题。
 */
public class OpenTelemetryReliableMessageTraceContextBridge implements ReliableMessageTraceContextBridge {

    private static final String PROPAGATED_PARENT_SPAN_NAME = "quick.reliable.message.propagated-parent";
    private static final TextMapGetter<Map<String, String>> MAP_GETTER = new TextMapGetter<>() {
        @Override
        public Iterable<String> keys(Map<String, String> carrier) {
            return carrier.keySet();
        }

        @Override
        public String get(Map<String, String> carrier, String key) {
            return carrier.get(key);
        }
    };

    private final Tracer tracer;
    private final Propagator propagator;
    private final OpenTelemetry openTelemetry;
    private final TextMapPropagator textMapPropagator;

    public OpenTelemetryReliableMessageTraceContextBridge() {
        this(OpenTelemetry.noop(), Tracer.NOOP, Propagator.NOOP);
    }

    public OpenTelemetryReliableMessageTraceContextBridge(OpenTelemetry openTelemetry,
                                                          Tracer tracer,
                                                          Propagator propagator) {
        this.openTelemetry = openTelemetry == null ? OpenTelemetry.noop() : openTelemetry;
        this.tracer = tracer == null ? Tracer.NOOP : tracer;
        this.propagator = propagator == null ? Propagator.NOOP : propagator;
        this.textMapPropagator = this.openTelemetry.getPropagators().getTextMapPropagator();
    }

    @Override
    public Map<String, String> captureCurrentContext() {
        if (!isNoopOpenTelemetry()) {
            Map<String, String> carrier = new LinkedHashMap<>();
            textMapPropagator.inject(Context.current(), carrier, Map::put);
            carrier.entrySet().removeIf(entry -> entry.getKey() == null
                    || entry.getKey().isBlank()
                    || entry.getValue() == null
                    || entry.getValue().isBlank());
            if (!carrier.isEmpty()) {
                return carrier;
            }
        }
        Span currentSpan = tracer.currentSpan();
        if (currentSpan == null || currentSpan.isNoop()) {
            return Map.of();
        }
        Map<String, String> carrier = new LinkedHashMap<>();
        propagator.inject(currentSpan.context(), carrier, Map::put);
        carrier.entrySet().removeIf(entry -> entry.getKey() == null
                || entry.getKey().isBlank()
                || entry.getValue() == null
                || entry.getValue().isBlank());
        return carrier;
    }

    @Override
    public TraceScope openScope(Map<String, String> attributes) {
        if (attributes == null || attributes.isEmpty() || !containsPropagationField(attributes)) {
            return NoopTraceScope.INSTANCE;
        }
        if (!isNoopOpenTelemetry()) {
            Context extracted = textMapPropagator.extract(Context.current(), attributes, MAP_GETTER);
            Scope scope = extracted.makeCurrent();
            return scope::close;
        }
        Span propagatedParentSpan = propagator.extract(attributes, Map::get)
                .name(PROPAGATED_PARENT_SPAN_NAME)
                .start();
        Tracer.SpanInScope scope = tracer.withSpan(propagatedParentSpan);
        return () -> {
            try {
                scope.close();
            } finally {
                propagatedParentSpan.end();
            }
        };
    }

    private boolean containsPropagationField(Map<String, String> attributes) {
        if (!isNoopOpenTelemetry()) {
            return textMapPropagator.fields().stream()
                    .anyMatch(field -> {
                        String value = attributes.get(field);
                        return value != null && !value.isBlank();
                    });
        }
        return propagator.fields().stream()
                .anyMatch(field -> {
                    String value = attributes.get(field);
                    return value != null && !value.isBlank();
                });
    }

    private boolean isNoopOpenTelemetry() {
        return openTelemetry == null || openTelemetry == OpenTelemetry.noop();
    }
}
