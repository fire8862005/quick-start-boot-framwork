package quick.start.boot.core.support;

import org.springframework.core.Ordered;

public interface ChainHandler<M> extends Ordered {

    /**
     * 当前责任链组件是否执行
     *
     * @return 当前责任链组件节点是否执行。true:执行、false:不执行
     */
    boolean canHandled(M message);

    /**
     * 执行责任链组件
     *
     * @param message 入参
     */
    void handler(M message);

    /**
     * 责任链组件标识
     *
     * @return
     */
    String mark();



}
