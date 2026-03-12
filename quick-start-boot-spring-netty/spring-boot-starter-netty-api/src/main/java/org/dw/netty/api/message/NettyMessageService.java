package org.dw.netty.api.message;

import java.util.List;
import java.util.Map;

import org.dw.netty.common.message.Message;

import io.netty.channel.Channel;

/**
 * Netty消息服务接口，提供消息发送、连接管理与别名绑定功能。
 *
 * @author praying
 * @date 2024/3/18 23:00
 * @description NettyMessageService
 */
public interface NettyMessageService {

    /**
     * 注册连接。
     *
     * @param connectionId 真实连接ID
     * @param channel 通道对象
     * @return 是否注册成功
     */
    boolean registerConnection(String connectionId, Channel channel);

    /**
     * 注销连接。
     *
     * @param connectionId 真实连接ID
     * @return 是否注销成功
     */
    boolean unregisterConnection(String connectionId);

    /**
     * 绑定业务别名到真实连接ID。
     *
     * @param aliasNamespace 别名命名空间
     * @param alias 别名值
     * @param connectionId 真实连接ID
     * @return 是否绑定成功
     */
    boolean bindConnectionAlias(String aliasNamespace, String alias, String connectionId);

    /**
     * 解绑业务别名。
     *
     * @param aliasNamespace 别名命名空间
     * @param alias 别名值
     * @return 是否解绑成功
     */
    boolean unbindConnectionAlias(String aliasNamespace, String alias);

    /**
     * 向指定真实连接发送消息。
     *
     * @param connectionId 真实连接ID
     * @param message 消息对象
     */
    void sendMessage(String connectionId, Message message);

    /**
     * 按业务别名发送消息。
     *
     * @param aliasNamespace 别名命名空间
     * @param alias 别名值
     * @param message 消息对象
     */
    void sendMessageByAlias(String aliasNamespace, String alias, Message message);

    /**
     * 广播消息给所有客户端。
     *
     * @param message 消息对象
     */
    void broadcastMessage(Message message);

    /**
     * 向多个指定真实连接发送消息。
     *
     * @param connectionIds 真实连接ID列表
     * @param message 消息对象
     */
    void sendMessageToMultipleByIds(List<String> connectionIds, Message message);

    /**
     * 获取当前活动连接数。
     *
     * @return 活动连接数
     */
    int getActiveConnectionCount();

    /**
     * 获取所有活动连接的真实连接ID列表。
     *
     * @return 连接标识符列表
     */
    List<String> getAllConnectionIds();

    /**
     * 获取连接统计信息。
     *
     * @return 统计信息
     */
    Map<String, Object> getConnectionStatistics();
}
