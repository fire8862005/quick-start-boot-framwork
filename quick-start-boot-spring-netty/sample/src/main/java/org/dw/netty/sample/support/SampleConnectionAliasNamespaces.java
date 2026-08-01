package org.dw.netty.sample.support;

/**
 * Sample 示例业务使用的连接别名命名空间。
 * <p>
 * 这些命名空间只属于 Sample 业务模型，不应上浮为框架默认语义。
 */
public final class SampleConnectionAliasNamespaces {

    /**
     * 示例登录用户名。
     */
    public static final String USERNAME = "sample-user";

    /**
     * 示例心跳 clientId。
     */
    public static final String CLIENT_ID = "sample-client";

    /**
     * 示例会话ID。
     */
    public static final String SESSION_ID = "sample-session";

    private SampleConnectionAliasNamespaces() {
        throw new UnsupportedOperationException("Utility class should not be instantiated");
    }

}
