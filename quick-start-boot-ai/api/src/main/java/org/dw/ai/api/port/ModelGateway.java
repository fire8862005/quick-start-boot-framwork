package org.dw.ai.api.port;

import org.dw.ai.api.model.AgentModelChatRequest;
import org.dw.ai.api.model.AgentModelChatResponse;

/**
 * 同步模型能力端口。
 * <p>
 * 保留该接口是为了保留“同步消费形态”，而不是保留独立同步内核。
 * 流式内核落地后，chat() 的实现应来自统一事件流聚合结果。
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
