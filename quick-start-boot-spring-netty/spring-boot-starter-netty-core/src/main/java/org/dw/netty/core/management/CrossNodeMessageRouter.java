package org.dw.netty.core.management;

import java.util.List;
import java.util.concurrent.CompletionStage;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.SendResult;

/**
 * 跨节点消息路由器。
 * <p>
 * 这是框架内部基础设施，只负责把消息从当前节点投递到远端节点， 不承担本地连接管理与目录查询职责。
 */
public interface CrossNodeMessageRouter {

    /**
     * 向远端节点投递单条消息。
     * @param connectionId 目标连接ID
     * @param targetNodeId 目标节点ID
     * @param message 消息体
     * @return 是否投递成功
     */
    CompletionStage<SendResult> sendToRemote(String connectionId, String targetNodeId, Message message);

    /**
     * 向多个远端节点广播消息。
     * @param targetNodeIds 目标节点ID列表
     * @param message 消息体
     * @return 预计投递的节点数或实际投递成功数
     */
    CompletionStage<List<SendResult>> broadcastToRemote(List<String> targetNodeIds, Message message);

}
