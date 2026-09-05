package org.dw.netty.core.management;

import java.util.List;
import java.util.concurrent.CompletionStage;

import org.dw.netty.api.message.Message;
import org.dw.netty.api.message.BatchSendResult;
import org.dw.netty.api.message.BroadcastResult;
import org.dw.netty.api.message.ConnectionStatistics;
import org.dw.netty.api.message.SendResult;

/**
 * 连接消息服务。
 * <p>
 * 这是框架内部基础设施服务，组合本地连接注册表、连接目录与跨节点路由， 对内部上层暴露统一的消息投递与连接统计能力。
 * <p>
 * 该接口保留 `*Service` 命名，但不作为业务应用推荐直接依赖的入口； 业务应用统一通过 `NettyMessageService` 使用公开消息投递能力。
 */
public interface ConnectionMessagingService {

    /**
     * 向指定连接发送消息。
     * @param connectionId 连接ID
     * @param message 消息体
     * @return 真实写入或跨节点投递完成后的结果
     */
    CompletionStage<SendResult> send(String connectionId, Message message);

    /**
     * 批量向多个连接发送消息。
     * @param connectionIds 目标连接ID列表
     * @param message 消息体
     */
    CompletionStage<BatchSendResult> sendToMultiple(List<String> connectionIds, Message message);

    /**
     * 广播消息。
     * @param message 消息体
     * @return 本地连接与远端节点的尝试数、成功数和失败明细
     */
    CompletionStage<BroadcastResult> broadcast(Message message);

    /**
     * 获取全量连接ID。
     * @return 连接ID列表
     */
    List<String> getAllConnectionIds();

    /**
     * 获取当前总连接数。
     * @return 总连接数
     */
    int getAllConnectionCount();

    /**
     * 获取连接统计信息。
     * @return 统计信息
     */
    ConnectionStatistics getConnectionStatistics();

}
