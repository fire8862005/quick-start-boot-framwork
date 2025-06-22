package org.dw.netty.service;

import io.netty.channel.Channel;
import io.netty.channel.ChannelId;

/**
 * 连接标识符注册服务，提供动态注册和更新业务标识符的功能
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description ConnectionIdRegistrationService
 */
public interface ConnectionIdRegistrationService {
    
    /**
     * 注册业务标识符
     * 
     * @param channel 通道对象
     * @param connectionId 业务标识符
     * @return 是否注册成功
     */
    boolean registerConnectionId(Channel channel, String connectionId);
    
    /**
     * 注册业务标识符（通过ChannelId）
     * 
     * @param channelId 通道ID
     * @param connectionId 业务标识符
     * @return 是否注册成功
     */
    boolean registerConnectionId(ChannelId channelId, String connectionId);
    
    /**
     * 更新业务标识符
     * 
     * @param oldConnectionId 旧的业务标识符
     * @param newConnectionId 新的业务标识符
     * @return 是否更新成功
     */
    boolean updateConnectionId(String oldConnectionId, String newConnectionId);
    
    /**
     * 移除业务标识符
     * 
     * @param connectionId 业务标识符
     * @return 是否移除成功
     */
    boolean removeConnectionId(String connectionId);
    
    /**
     * 移除业务标识符（通过ChannelId）
     * 
     * @param channelId 通道ID
     * @return 是否移除成功
     */
    boolean removeConnectionId(ChannelId channelId);
    
    /**
     * 获取业务标识符（通过ChannelId）
     * 
     * @param channelId 通道ID
     * @return 业务标识符
     */
    String getConnectionId(ChannelId channelId);
    
    /**
     * 获取ChannelId（通过业务标识符）
     * 
     * @param connectionId 业务标识符
     * @return 通道ID
     */
    ChannelId getChannelId(String connectionId);
    
    /**
     * 检查业务标识符是否存在
     * 
     * @param connectionId 业务标识符
     * @return 是否存在
     */
    boolean hasConnectionId(String connectionId);
    
    /**
     * 检查ChannelId是否存在
     * 
     * @param channelId 通道ID
     * @return 是否存在
     */
    boolean hasChannelId(ChannelId channelId);
    
    /**
     * 获取所有业务标识符
     * 
     * @return 业务标识符列表
     */
    java.util.List<String> getAllConnectionIds();
    
    /**
     * 获取所有ChannelId
     * 
     * @return ChannelId列表
     */
    java.util.List<ChannelId> getAllChannelIds();
    
    /**
     * 获取连接统计信息
     * 
     * @return 统计信息
     */
    java.util.Map<String, Object> getStatistics();
} 