package org.dw.netty.core.management;

import io.netty.channel.Channel;

/**
 * 连接注册服务。
 * <p>
 * 只负责连接建立与断开时的本地注册、目录登记，不承担消息投递职责。
 */
public interface ConnectionRegistrationService {

    /**
     * 注册连接。
     *
     * @param connectionId 连接ID
     * @param channel 通道对象
     * @return 是否注册成功
     */
    boolean registerConnection(String connectionId, Channel channel);

    /**
     * 注销连接。
     *
     * @param connectionId 连接ID
     * @return 是否注销成功
     */
    boolean unregisterConnection(String connectionId);
}
