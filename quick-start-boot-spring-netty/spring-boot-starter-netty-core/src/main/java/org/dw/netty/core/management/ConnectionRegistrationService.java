package org.dw.netty.core.management;

import io.netty.channel.Channel;

/**
 * 连接注册服务。
 * <p>
 * 这是框架内部基础设施服务，只负责连接建立与断开时的本地注册、目录登记，
 * 不承担消息投递职责，也不作为业务应用推荐直接依赖的入口。
 * <p>
 * 业务应用统一通过 `NettyMessageService` 使用公开连接能力。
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
