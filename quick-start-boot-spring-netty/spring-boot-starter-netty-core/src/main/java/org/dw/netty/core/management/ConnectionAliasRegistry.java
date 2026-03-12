package org.dw.netty.core.management;

/**
 * 连接别名注册表。
 * <p>
 * 负责维护“业务别名命名空间 + 别名值”到真实 connectionId 的映射关系。
 * 具体业务语义（例如用户名、clientId、sessionId）应由上层业务自行定义，
 * 框架层只提供通用别名索引能力。
 */
public interface ConnectionAliasRegistry {

    /**
     * 绑定业务别名到真实连接ID。
     *
     * @param aliasNamespace 别名命名空间
     * @param alias 别名值
     * @param connectionId 真实连接ID
     * @return 是否绑定成功
     */
    boolean bindAlias(String aliasNamespace, String alias, String connectionId);

    /**
     * 解绑指定别名。
     *
     * @param aliasNamespace 别名命名空间
     * @param alias 别名值
     * @return 是否解绑成功
     */
    boolean unbindAlias(String aliasNamespace, String alias);

    /**
     * 解绑某个连接ID下挂载的全部别名。
     *
     * @param connectionId 真实连接ID
     */
    void unbindAll(String connectionId);

    /**
     * 按“命名空间 + 别名值”解析真实连接ID。
     *
     * @param aliasNamespace 别名命名空间
     * @param alias 别名值
     * @return 真实连接ID；若无法解析则返回 null
     */
    String resolveConnectionId(String aliasNamespace, String alias);
}
