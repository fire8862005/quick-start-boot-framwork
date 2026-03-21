package org.dw.observability.api;

/**
 * 平台级可观测性标签扩展 SPI。
 */
@FunctionalInterface
public interface QuickObservabilityTagCustomizer {

    /**
     * 允许各模块或业务应用在统一 observation 上追加标签。
     *
     * @param context 标签上下文
     */
    void customize(QuickObservabilityTagContext context);
}
