package org.dw.netty.api.message;

import java.util.List;
import java.util.Map;

import org.dw.netty.common.message.Message;

import io.netty.channel.Channel;

/**
 * Netty消息服务接口，提供消息发送和连接管理功能
 * 
 * @author praying
 * @date 2024/3/18 23:00
 * @description NettyMessageService
 */
public interface NettyMessageService {

    /**
     * 注册连接
     *
     * @param connectionId 连接ID
     * @param channel 通道对象
     * @return 是否注册成功
     */
    boolean registerConnection(String connectionId, Channel channel);

    /**
     * 注销连接
     *
     * @param connectionId 连接ID
     * @return 是否注销成功
     */
    boolean unregisterConnection(String connectionId);

    /**
     * 向指定客户端发送消息（通过连接标识符）
     * 
     * @param connectionId 连接标识符（可以是客户端ID、用户ID等）
     * @param message 消息对象
     */
    void sendMessage(String connectionId, Message message);

    /**
     * 广播消息给所有客户端
     * 
     * @param message 消息对象
     */
    void broadcastMessage(Message message);

    /**
     * 向多个指定客户端发送消息（通过连接标识符）
     * 
     * @param connectionIds 连接标识符列表
     * @param message 消息对象
     */
    void sendMessageToMultipleByIds(List<String> connectionIds, Message message);

    /**
     * 获取当前活动连接数
     *
     * @return 活动连接数
     */
    int getActiveConnectionCount();


    /**
     * 获取所有活动连接的标识符列表
     * 
     * @return 连接标识符列表
     */
    List<String> getAllConnectionIds();
    
    /**
     * 获取连接统计信息
     * 
     * @return 统计信息
     */
    Map<String, Object> getConnectionStatistics();
} 