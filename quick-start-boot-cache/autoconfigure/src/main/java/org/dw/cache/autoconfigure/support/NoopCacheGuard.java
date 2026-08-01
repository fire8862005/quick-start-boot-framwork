package org.dw.cache.autoconfigure.support;

import org.dw.cache.core.guard.CacheGuard;

/**
 * 空实现缓存准入保护器。
 */
public class NoopCacheGuard implements CacheGuard {

    @Override
    public boolean allow(String resourceName) {
        return true;
    }

    @Override
    public void onSuccess(String resourceName) {
        // no-op
    }

    @Override
    public void onFailure(String resourceName, Throwable failure) {
        // no-op
    }

}
