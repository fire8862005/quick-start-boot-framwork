package org.dw.netty.core.management;

import java.util.List;
import java.util.Map;

import org.dw.netty.common.message.Message;

/**
 * 连接消息服务。
 * <p>
 * 组合本地连接注册表、连接目录与跨节点路由，对上层暴露统一的消息投递与连接统计能力。
 */
public interface ConnectionMessagingService {

    /**
     * 向指定连接发送消息。
     *
     * @param connectionId 连接ID
     * @param message 消息体
     * @return 是否发送成功
     */
    boolean sendMessage(String connectionId, Message message);

    /**
     * 批量向多个连接发送消息。
     *
     * @param connectionIds 目标连接ID列表
     * @param message 消息体
     */
    void sendToMultipleByIds(List<String> connectionIds, Message message);

    /**
     * 广播消息。
     *
     * @param message 消息体
     * @return 发送成功的本地连接数与远端节点投递数之和
     */
    int broadcast(Message message);

    /**
     * 获取全量连接ID。
     *
     * @return 连接ID列表
     */
    List<String> getAllConnectionIds();

    /**
     * 获取当前总连接数。
     *
     * @return 总连接数
     */
    int getAllConnectionCount();

    /**
     * 获取连接统计信息。
     *
     * @return 统计信息
     */
    Map<String, Object> getConnectionStatistics();
}
