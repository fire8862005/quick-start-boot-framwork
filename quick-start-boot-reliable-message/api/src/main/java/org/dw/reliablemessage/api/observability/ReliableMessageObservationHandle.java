package org.dw.reliablemessage.api.observability;

import org.dw.reliablemessage.api.model.ReliableMessage;

/**
 * 可靠消息观测作用域。
 */
public interface ReliableMessageObservationHandle {

    ReliableMessageObservationHandle NO_OP = new ReliableMessageObservationHandle() {
        @Override
        public void enrichMessage(ReliableMessage<?> message) {
        }

        @Override
        public void stop(String result, String code, Throwable error) {
        }
    };

    /**
     * 在当前线程打开一段观测作用域。
     * <p>
     * 调用方应在真正执行业务逻辑、日志输出、异步回调处理前显式进入该作用域，
     * 这样 tracing 与 MDC 才能和当前线程绑定。
     *
     * @return 可关闭作用域
     */
    default ObservationScope openScope() {
        return NoopObservationScope.INSTANCE;
    }

    /**
     * 当消息在运行时已经成功解码后，把消息主语义补充进当前观测作用域。
     *
     * @param message 已解码消息
     */
    void enrichMessage(ReliableMessage<?> message);

    /**
     * 结束观测作用域。
     *
     * @param result 结果类型
     * @param code   结果码
     * @param error  异常对象
     */
    void stop(String result, String code, Throwable error);

    /**
     * 观测线程作用域。
     */
    @FunctionalInterface
    interface ObservationScope extends AutoCloseable {

        @Override
        void close();
    }

    enum NoopObservationScope implements ObservationScope {
        INSTANCE;

        @Override
        public void close() {
        }
    }
}
