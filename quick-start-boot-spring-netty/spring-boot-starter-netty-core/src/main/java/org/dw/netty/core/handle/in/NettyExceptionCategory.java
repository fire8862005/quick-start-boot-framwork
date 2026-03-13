package org.dw.netty.core.handle.in;

/**
 * Netty 内部异常分类。
 * <p>
 * 用于统一描述框架在启动期和运行期遇到的异常类别，便于日志、指标和排障收口。
 */
public enum NettyExceptionCategory {
    STARTUP,
    PROTOCOL_DEFINITION,
    CODEC,
    MESSAGE_DISPATCH,
    CONNECTION_ROUTE,
    BUSINESS,
    SYSTEM
}
