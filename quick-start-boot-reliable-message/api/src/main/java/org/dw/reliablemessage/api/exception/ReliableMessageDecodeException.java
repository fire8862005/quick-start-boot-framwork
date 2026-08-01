package org.dw.reliablemessage.api.exception;

import java.util.Map;

/**
 * 解码异常。
 */
public class ReliableMessageDecodeException extends ReliableMessageException {

    public ReliableMessageDecodeException(String message, Throwable cause, Map<String, Object> context) {
        super("reliable-message.decode", message, cause, false, context);
    }

}
