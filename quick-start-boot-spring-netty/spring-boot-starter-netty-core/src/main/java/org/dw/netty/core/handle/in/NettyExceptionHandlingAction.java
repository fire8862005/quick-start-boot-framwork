package org.dw.netty.core.handle.in;

/**
 * Netty 内部异常处理动作。
 * <p>
 * 用于统一描述异常处理出口，便于日志与指标口径保持一致。
 */
public enum NettyExceptionHandlingAction {
    FAIL_STARTUP,
    CLOSE_CONNECTION,
    WRITE_PROTOCOL_ERROR,
    PROPAGATE_BUSINESS
}
