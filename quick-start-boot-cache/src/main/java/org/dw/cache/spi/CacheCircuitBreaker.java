package org.dw.cache.spi;

import java.util.concurrent.TimeUnit;

/**
 * 熔断器 SPI（对齐 Resilience4j 2.3.0 时长型接口）。
 */
public interface CacheCircuitBreaker {
    boolean allow(String resource);

    void onSuccess(String resource, long duration, TimeUnit unit);

    void onError(String resource, long duration, TimeUnit unit, Throwable t);
}

