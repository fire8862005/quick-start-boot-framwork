package org.dw.observability.api;

/**
 * 平台级统一观测约定。
 */
public final class QuickObservationConventions {

    public static final String LOW_CARDINALITY_PROVIDER = "provider";
    public static final String LOW_CARDINALITY_MODE = "mode";
    public static final String LOW_CARDINALITY_RESULT = "result";
    public static final String LOW_CARDINALITY_TYPE = "type";
    public static final String LOW_CARDINALITY_SUBTYPE = "subtype";

    private QuickObservationConventions() {
    }

    /**
     * 把空值统一收敛成可观测系统可接受的标签值，避免出现空 tag。
     *
     * @param value 原始值
     * @return 规范化后的标签值
     */
    public static String normalizeTagValue(String value) {
        return value == null || value.isBlank() ? "unknown" : value.trim();
    }
}
