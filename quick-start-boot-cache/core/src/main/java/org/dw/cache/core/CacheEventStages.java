package org.dw.cache.core;

/**
 * 统一缓存事件与失败阶段常量。
 */
public final class CacheEventStages {

    public static final String LOCAL_READ = "local-read";

    public static final String REMOTE_READ = "remote-read";

    public static final String LOCAL_BACKFILL = "local-backfill";

    public static final String LOAD = "load";

    public static final String REMOTE_WRITE = "remote-write";

    public static final String LOCAL_WRITE = "local-write";

    public static final String INVALIDATE = "invalidate";

    public static final String LEASE = "lease";

    public static final String REFRESH = "refresh";

    public static final String READ = "read";

    public static final String WRITE = "write";

    public static final String EVICT = "evict";

    private CacheEventStages() {
    }

}
