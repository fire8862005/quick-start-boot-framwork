package org.dw.netty.core.handle.in;

import org.dw.netty.common.message.Message;

/**
 * 分发信封。
 * <p>
 * 在 I/O 线程与业务线程之间传递统一业务消息，同时携带进入业务线程池前的时间戳。
 */
public record DispatchEnvelope(
        Message message,
        long enqueueNanoTime) {
}
