package org.dw.ai.api.port;

import org.dw.ai.api.model.ModelStreamEvent;

/**
 * 接收模型流事件的回调集合，覆盖事件、完成与异常三类情况。
 */
public interface ModelStreamSink {

    void onEvent(ModelStreamEvent event);

    void onComplete();

    void onError(Throwable throwable);

}
