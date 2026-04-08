package org.dw.ai.api.port;

import org.dw.ai.api.model.AgentModelChatRequest;

/**
 * 以流方式驱动模型对话的能力端口，输入请求与流化的结果接收器。
 */
public interface StreamingModelGateway {

    void streamChat(AgentModelChatRequest request, ModelStreamSink sink);

}
