package org.dw.netty.api.inbound;

/**
 * 入站统一预处理失败策略。
 * <p>
 * 用于声明单个入站预处理钩子失败后，框架应阻断后续分发还是记录后继续。
 */
public enum InboundInterceptorFailurePolicy {

    /**
     * 钩子失败后阻断后续消息分发。
     */
    BLOCK,

    /**
     * 钩子失败后记录日志与指标，并继续后续消息分发。
     */
    CONTINUE

}
