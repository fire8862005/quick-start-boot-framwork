package org.dw.netty.core.message;

/**
 * 入站统一预处理失败策略。
 */
public enum InboundInterceptorFailurePolicy {

    /**
     * 钩子失败后阻断后续分发。
     */
    BLOCK,

    /**
     * 钩子失败后记录日志与指标，并继续后续分发。
     */
    CONTINUE
}
