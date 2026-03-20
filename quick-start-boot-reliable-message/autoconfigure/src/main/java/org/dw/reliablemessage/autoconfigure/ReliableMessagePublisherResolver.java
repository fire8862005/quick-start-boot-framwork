package org.dw.reliablemessage.autoconfigure;

/**
 * 逻辑发布器解析器。
 */
public interface ReliableMessagePublisherResolver {

    /**
     * 解析逻辑发布器并返回已经展开 provider 配置后的结果。
     *
     * @param publisherName 逻辑发布器名
     * @return 已解析发布器定义
     */
    ResolvedPublisherDefinition resolveRequired(String publisherName);
}
