package org.dw.reliablemessage.api.exception;

import java.util.Map;

/**
 * 配置异常。
 */
public class ReliableMessageConfigurationException extends ReliableMessageException {

    public ReliableMessageConfigurationException(String message) {
        super("reliable-message.configuration", message);
    }

    public ReliableMessageConfigurationException(String message, Throwable cause, Map<String, Object> context) {
        super("reliable-message.configuration", message, cause, false, context);
    }

}
