package org.dw.reliablemessage.api.exception;

import java.util.Map;

/**
 * 业务处理异常。
 */
public class ReliableMessageHandleException extends ReliableMessageException {

    public ReliableMessageHandleException(String message, Throwable cause, boolean retryable,
            Map<String, Object> context) {
        super("reliable-message.handle", message, cause, retryable, context);
    }

}
