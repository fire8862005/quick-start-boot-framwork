package org.dw.cache.api.port;

import org.dw.cache.api.model.CacheFailure;

/**
 * 缓存失败处理端口。
 */
public interface CacheFailureHandler {

    void handle(CacheFailure failure);

}
