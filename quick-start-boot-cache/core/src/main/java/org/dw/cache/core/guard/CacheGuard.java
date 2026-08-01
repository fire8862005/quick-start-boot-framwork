package org.dw.cache.core.guard;

/**
 * 缓存准入保护器。
 */
public interface CacheGuard {

    boolean allow(String resourceName);

    void onSuccess(String resourceName);

    void onFailure(String resourceName, Throwable failure);

}
