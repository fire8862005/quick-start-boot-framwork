package org.dw.ai.api.port;

import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;

/**
 * 模型统一能力端口。
 */
public interface ModelGateway {

    /**
     * 执行一次聊天补全。
     *
     * @param request 聊天请求
     * @return 聊天结果
     */
    AgentModelChatResponse chat(AgentModelChatRequest request);

    /**
     * 对一段文本执行 embedding。
     *
     * @param text 文本内容
     * @return 向量结果
     */
    float[] embed(String text);

}
