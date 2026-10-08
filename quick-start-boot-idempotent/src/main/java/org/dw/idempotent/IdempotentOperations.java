package org.dw.idempotent;

/** 同步业务防重入口；成功记录存活期间重复调用会被拒绝，不缓存业务返回值。 */
public interface IdempotentOperations {

    <T> T execute(IdempotentRequest request, IdempotentAction<T> action) throws Throwable;

}
