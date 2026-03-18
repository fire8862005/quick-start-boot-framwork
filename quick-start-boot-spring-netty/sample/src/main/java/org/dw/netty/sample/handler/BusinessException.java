package org.dw.netty.sample.handler;

import java.io.Serial;

import quick.start.boot.core.exception.BaseException;

/**
 * 业务异常基类
 * <p>
 * 用于表示可预期的业务错误，如参数校验失败、权限不足等。
 * 这类异常会被 Sample 的统一异常处理链识别为“可预期失败”，而不是系统级错误。
 */
public class BusinessException extends BaseException {
    
    @Serial
    private static final long serialVersionUID = 1L;

    public BusinessException(String errorCode, String message) {
        super(errorCode,message);
    }
}
