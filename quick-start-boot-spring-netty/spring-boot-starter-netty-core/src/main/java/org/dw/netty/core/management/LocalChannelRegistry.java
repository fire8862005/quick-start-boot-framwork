package org.dw.netty.core.management;

import java.util.List;

import io.netty.channel.Channel;

/**
 * 本地连接注册表
 * <p>
 * 只负责当前 JVM 内 connectionId 与 Channel 的映射维护，
 * 不承担跨节点目录查询与消息路由职责。
 */
public interface LocalChannelRegistry {

    /**
     * 注册本地连接
     *
     * @param connectionId 连接ID
     * @param channel 本地通道
     * @return 是否注册成功
     */
    boolean registerConnection(String connectionId, Channel channel);

    /**
     * 注销本地连接
     *
     * @param connectionId 连接ID
     * @return 是否注销成功
     */
    boolean unregisterConnection(String connectionId);

    /**
     * 判断本地连接是否存在
     *
     * @param connectionId 连接ID
     * @return 是否存在
     */
    boolean exists(String connectionId);

    /**
     * 获取本地通道
     *
     * @param connectionId 连接ID
     * @return 本地通道
     */
    Channel getChannel(String connectionId);

    /**
     * 获取本地连接ID列表
     *
     * @return 本地连接ID列表
     */
    List<String> getConnectionIds();

    /**
     * 获取本地通道列表
     *
     * @return 本地通道列表
     */
    List<Channel> getChannels();

    /**
     * 获取本地连接数
     *
     * @return 本地连接数
     */
    int size();

    /**
     * 统计活跃本地连接数
     *
     * @return 活跃连接数
     */
    long countActiveChannels();
}
