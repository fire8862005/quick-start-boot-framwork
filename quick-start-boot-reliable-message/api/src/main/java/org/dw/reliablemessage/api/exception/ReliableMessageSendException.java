package org.dw.reliablemessage.api.exception;

import java.util.Map;

/**
 * 发送异常。
 */
public class ReliableMessageSendException extends ReliableMessageException {

    public ReliableMessageSendException(String message, Throwable cause, boolean retryable,
            Map<String, Object> context) {
        super("reliable-message.send", message, cause, retryable, context);
    }

}
