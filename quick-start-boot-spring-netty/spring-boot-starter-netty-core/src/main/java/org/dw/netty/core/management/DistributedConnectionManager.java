package org.dw.netty.core.management;

import java.util.List;
import java.util.Map;

import org.dw.netty.common.message.Message;

import io.netty.channel.Channel;

/**
 * 分布式连接管理器接口
 * <p>
 * 定义了分布式环境下连接管理的基本功能。
 * 实现此接口可以提供跨节点的连接管理能力，
 * 支持在多节点部署场景下进行连接查找、消息发送等操作。
 * 
 * @author praying
 * @date 2024/08/28
 */
public interface DistributedConnectionManager {
    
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
     * 判断连接是否存在（可能在其他节点上）
     * 
     * @param connectionId 连接ID
     * @return 连接是否存在
     */
    boolean exists(String connectionId);
    
    /**
     * 获取连接所在节点ID
     * 
     * @param connectionId 连接ID
     * @return 节点ID，如果连接不存在则返回null
     */
    String getNodeId(String connectionId);
    
    /**
     * 获取本地连接
     * 
     * @param connectionId 连接ID
     * @return 通道对象，如果连接不在本节点则返回null
     */
    Channel getLocalChannel(String connectionId);
    
    /**
     * 向指定连接发送消息
     * <p>
     * 如果连接在本节点上，直接发送；
     * 如果连接在其他节点上，通过分布式消息机制发送。
     * 
     * @param connectionId 连接ID
     * @param message 消息对象
     * @return 是否发送成功
     */
    boolean sendMessage(String connectionId, Message message);

    /**
     * 向多个指定连接发送消息（通过业务标识符）
     *
     * @param connectionIds 业务标识符列表
     * @param message 消息对象
     */
    void sendToMultipleByIds(List<String> connectionIds, Message message);
    /**
     * 广播消息给所有连接
     * 
     * @param message 消息对象
     * @return 成功发送的连接数
     */
    int broadcast(Message message);
    
    /**
     * 获取当前节点ID
     * 
     * @return 节点ID
     */
    String getCurrentNodeId();
    
    /**
     * 获取所有活跃节点ID
     * 
     * @return 节点ID列表
     */
    List<String> getAllNodeIds();
    
    /**
     * 获取当前节点上的所有连接ID
     * 
     * @return 连接ID列表
     */
    List<String> getLocalConnectionIds();
    
    /**
     * 获取所有连接ID（跨节点）
     * 
     * @return 连接ID列表
     */
    List<String> getAllConnectionIds();

    /**
     * 获取当前活动连接数
     *
     * @return 活动连接数
     */
    int getAllConnectionIdsCount();
    /**
     * 获取连接统计信息
     * 
     * @return 统计信息
     */
    Map<String, Object> getStatistics();
} 