package org.dw.netty.core.management;

import java.util.List;

/**
 * 连接目录。
 * <p>
 * 这是框架内部基础设施，只负责 connectionId 与 nodeId 的目录维护，
 * 以及全局连接/节点查询。
 */
public interface ConnectionDirectory {

    /**
     * 注册连接目录信息。
     *
     * @param connectionId 连接ID
     * @param nodeId 节点ID
     * @param remoteAddress 远端地址
     * @return 是否注册成功
     */
    boolean registerConnection(String connectionId, String nodeId, String remoteAddress);

    /**
     * 注销连接目录信息。
     *
     * @param connectionId 连接ID
     * @return 是否注销成功
     */
    boolean unregisterConnection(String connectionId);

    /**
     * 判断连接目录中是否存在。
     *
     * @param connectionId 连接ID
     * @return 是否存在
     */
    boolean exists(String connectionId);

    /**
     * 获取连接所在节点ID。
     *
     * @param connectionId 连接ID
     * @return 节点ID
     */
    String getNodeId(String connectionId);

    /**
     * 获取全量连接ID列表。
     *
     * @return 连接ID列表
     */
    List<String> getAllConnectionIds();

    /**
     * 获取活跃节点ID列表。
     *
     * @return 节点ID列表
     */
    List<String> getAllNodeIds();
}
