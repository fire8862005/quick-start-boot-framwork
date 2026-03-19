package org.dw.reliablemessage.api.model;

import java.io.Serializable;

/**
 * 可靠消息体。
 *
 * @param messageKey 业务主键
 * @param payload    业务载荷
 * @param <T>        载荷类型
 */
public record ReliableMessageBody<T>(
        String messageKey,
        T payload
) implements Serializable {
}
