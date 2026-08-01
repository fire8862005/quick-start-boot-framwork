package org.dw.observability.api;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 可观测性标签扩展上下文。
 */
public final class QuickObservabilityTagContext {

    private final String domain;

    private final String observationName;

    private final Map<String, String> lowCardinalityTags = new LinkedHashMap<>();

    private final Map<String, String> highCardinalityTags = new LinkedHashMap<>();

    private final Map<String, Object> attributes = new LinkedHashMap<>();

    public QuickObservabilityTagContext(String domain, String observationName) {
        this.domain = domain;
        this.observationName = observationName;
    }

    public String domain() {
        return domain;
    }

    public String observationName() {
        return observationName;
    }

    public Map<String, String> lowCardinalityTags() {
        return lowCardinalityTags;
    }

    public Map<String, String> highCardinalityTags() {
        return highCardinalityTags;
    }

    public Map<String, Object> attributes() {
        return attributes;
    }

    public QuickObservabilityTagContext lowCardinalityTag(String key, String value) {
        if (key != null && !key.isBlank() && value != null && !value.isBlank()) {
            lowCardinalityTags.put(key.trim(), value.trim());
        }
        return this;
    }

    public QuickObservabilityTagContext highCardinalityTag(String key, String value) {
        if (key != null && !key.isBlank() && value != null && !value.isBlank()) {
            highCardinalityTags.put(key.trim(), value.trim());
        }
        return this;
    }

    public QuickObservabilityTagContext attribute(String key, Object value) {
        if (key != null && !key.isBlank() && value != null) {
            attributes.put(key.trim(), value);
        }
        return this;
    }

}
