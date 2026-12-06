package org.dw.cache.core;

/**
 * 单个执行模型的远程能力描述，用于全局启动兜底校验，不引入任何可选技术栈类型。
 */
public record CacheRemoteCapabilityDescriptor(String model, boolean defaultGateway, boolean remoteStoreAvailable,
        boolean invalidationBusAvailable) {

}
