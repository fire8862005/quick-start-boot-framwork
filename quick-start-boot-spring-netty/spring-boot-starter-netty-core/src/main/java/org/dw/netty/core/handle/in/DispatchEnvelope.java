package org.dw.netty.core.handle.in;

import org.dw.netty.common.message.Message;

/**
 * 分发信封。
 * <p>
 * 在 I/O 线程与业务线程之间传递统一业务消息，同时携带进入业务线程池前的时间戳。
 */
public record DispatchEnvelope(
        /**
         * 真正要分发的统一业务消息。
         */
        Message message,
        /**
         * 消息离开 I/O 线程、准备进入业务线程池前的纳秒时间戳。
         */
        long enqueueNanoTime) {
}
