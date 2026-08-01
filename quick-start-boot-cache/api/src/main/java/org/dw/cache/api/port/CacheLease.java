package org.dw.cache.api.port;

import java.time.Duration;

/**
 * 与线程无关的缓存租约。
 */
public interface CacheLease extends AutoCloseable {

    String resourceKey();

    String ownerToken();

    boolean renew(Duration leaseTime);

    @Override
    void close();

}
