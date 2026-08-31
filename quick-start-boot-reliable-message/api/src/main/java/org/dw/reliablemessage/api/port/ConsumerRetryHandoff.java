package org.dw.reliablemessage.api.port;

import org.dw.reliablemessage.api.store.model.ConsumerRetryHandoffCommand;

/**
 * 首次失败到应用侧 retry 的复合交接端口。
 */
public interface ConsumerRetryHandoff {

    /**
     * 把 retry task、持久化 block 和 claim 等待态切换作为一个可恢复的交接单元完成。
     */
    boolean handoffConsumerMessageToRetry(ConsumerRetryHandoffCommand command);

}
