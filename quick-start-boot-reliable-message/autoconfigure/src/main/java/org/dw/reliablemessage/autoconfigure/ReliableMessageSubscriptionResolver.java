package org.dw.reliablemessage.autoconfigure;

/**
 * 逻辑订阅解析器。
 */
public interface ReliableMessageSubscriptionResolver {

    /**
     * 解析逻辑订阅。
     *
     * @param subscriptionName 逻辑订阅名
     * @return 已解析订阅定义
     */
    ResolvedSubscriptionDefinition resolveRequired(String subscriptionName);

    /**
     * 尝试解析逻辑订阅。
     *
     * @param subscriptionName 逻辑订阅名
     * @return 已解析订阅定义；未声明时返回 {@code null}
     */
    ResolvedSubscriptionDefinition resolveOptional(String subscriptionName);
}
