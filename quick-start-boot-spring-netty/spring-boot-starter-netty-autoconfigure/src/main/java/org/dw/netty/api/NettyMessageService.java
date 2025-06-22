package org.dw.netty.api;

import java.util.List;
import java.util.Map;

import org.dw.netty.message.Message;

import io.netty.channel.Channel;
import io.netty.channel.ChannelId;

/**
 * Netty消息服务接口，提供消息发送和连接管理功能
 * 
 * @author praying
 * @date 2024/3/18 23:00
 * @description NettyMessageService
 */
public interface NettyMessageService {
    
    /**
     * 向指定客户端发送消息（通过ChannelId）
     * 
     * @param channelId 客户端连接ID
     * @param message 消息对象
     */
    void sendMessage(ChannelId channelId, Message message);
    
    /**
     * 向指定客户端发送消息（通过ChannelId）
     * 
     * @param channelId 客户端连接ID
     * @param message 消息对象
     */
    void sendMessage(ChannelId channelId, Object message);
    
    /**
     * 向指定客户端发送消息（通过Channel对象）
     * 
     * @param channel 客户端连接对象
     * @param message 消息对象
     */
    void sendMessage(Channel channel, Message message);
    
    /**
     * 向指定客户端发送消息（通过Channel对象）
     * 
     * @param channel 客户端连接对象
     * @param message 消息对象
     */
    void sendMessage(Channel channel, Object message);
    
    /**
     * 向指定客户端发送消息（通过连接标识符）
     * 
     * @param connectionId 连接标识符（可以是客户端ID、用户ID等）
     * @param message 消息对象
     */
    void sendMessage(String connectionId, Message message);
    
    /**
     * 向指定客户端发送消息（通过连接标识符）
     * 
     * @param connectionId 连接标识符（可以是客户端ID、用户ID等）
     * @param message 消息对象
     */
    void sendMessage(String connectionId, Object message);
    
    /**
     * 广播消息给所有客户端
     * 
     * @param message 消息对象
     */
    void broadcastMessage(Message message);
    
    /**
     * 广播消息给所有客户端
     * 
     * @param message 消息对象
     */
    void broadcastMessage(Object message);
    
    /**
     * 向多个指定客户端发送消息
     * 
     * @param channelIds 客户端连接ID列表
     * @param message 消息对象
     */
    void sendMessageToMultiple(List<ChannelId> channelIds, Message message);
    
    /**
     * 向多个指定客户端发送消息
     * 
     * @param channelIds 客户端连接ID列表
     * @param message 消息对象
     */
    void sendMessageToMultiple(List<ChannelId> channelIds, Object message);
    
    /**
     * 向多个指定客户端发送消息（通过连接标识符）
     * 
     * @param connectionIds 连接标识符列表
     * @param message 消息对象
     */
    void sendMessageToMultipleByIds(List<String> connectionIds, Message message);
    
    /**
     * 向多个指定客户端发送消息（通过连接标识符）
     * 
     * @param connectionIds 连接标识符列表
     * @param message 消息对象
     */
    void sendMessageToMultipleByIds(List<String> connectionIds, Object message);
    
    /**
     * 获取当前活动连接数
     * 
     * @return 活动连接数
     */
    int getActiveConnectionCount();
    
    /**
     * 检查指定连接是否活跃
     * 
     * @param channelId 客户端连接ID
     * @return 是否活跃
     */
    boolean isConnectionActive(ChannelId channelId);
    
    /**
     * 检查指定连接是否活跃（通过连接标识符）
     * 
     * @param connectionId 连接标识符
     * @return 是否活跃
     */
    boolean isConnectionActive(String connectionId);
    
    /**
     * 关闭指定连接
     * 
     * @param channelId 客户端连接ID
     */
    void closeConnection(ChannelId channelId);
    
    /**
     * 关闭指定连接（通过连接标识符）
     * 
     * @param connectionId 连接标识符
     */
    void closeConnection(String connectionId);
    
    /**
     * 获取所有活动连接的ChannelId列表
     * 
     * @return ChannelId列表
     */
    List<ChannelId> getAllChannelIds();
    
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