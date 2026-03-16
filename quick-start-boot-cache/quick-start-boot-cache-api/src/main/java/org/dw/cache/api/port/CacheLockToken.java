package org.dw.cache.api.port;

/**
 * 分布式锁令牌。
 */
public interface CacheLockToken extends AutoCloseable {

    @Override
    void close();
}
