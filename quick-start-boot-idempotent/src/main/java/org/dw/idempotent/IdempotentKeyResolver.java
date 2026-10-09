package org.dw.idempotent;

/** 应用实现的取键策略；每次调用读取当前上下文，不得缓存当前用户或请求标识。 */
@FunctionalInterface
public interface IdempotentKeyResolver {

    String resolve(KeyResolutionContext context);

}
