package org.dw.reliablemessage.core.transport;

/**
 * 传输层消费容器句柄。
 */
public interface MessageTransportConsumerHandle {

    /**
     * 启动消费容器。
     */
    void start();

    /**
     * 停止消费容器。
     */
    void stop();

    /**
     * 是否正在运行。
     *
     * @return 运行状态
     */
    boolean isRunning();
}
