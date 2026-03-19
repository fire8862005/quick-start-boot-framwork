package org.dw.reliablemessage.core.listener;

import org.dw.reliablemessage.api.listener.ListenerDefinition;

/**
 * 已注册监听器。
 *
 * @param definition 监听器定义
 * @param invoker    调用器
 */
public record RegisteredListener(
        ListenerDefinition definition,
        ListenerInvoker invoker
) {
}
