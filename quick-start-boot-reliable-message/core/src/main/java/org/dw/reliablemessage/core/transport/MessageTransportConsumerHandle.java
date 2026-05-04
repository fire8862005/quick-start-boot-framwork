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

    /**
     * 当前 provider handle 是否支持运行时 pause/resume。
     */
    default boolean supportsPauseResume() {
        return false;
    }

    /**
     * 暂停当前消费容器。
     * <p>
     * 1 期只要求“当前实例级止血”，不承诺集群范围联动。
     */
    default void pause() {
        throw new UnsupportedOperationException("当前 consumer handle 不支持 pause");
    }

    /**
     * 恢复当前消费容器。
     */
    default void resume() {
        throw new UnsupportedOperationException("当前 consumer handle 不支持 resume");
    }

    /**
     * 当前消费容器是否处于人工暂停状态。
     */
    default boolean isPaused() {
        return false;
    }

}
