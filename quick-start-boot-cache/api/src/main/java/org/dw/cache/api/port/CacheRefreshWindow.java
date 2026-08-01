package org.dw.cache.api.port;

import java.time.Duration;

/**
 * 逻辑过期刷新抑制窗口。
 *
 * <p>
 * 实现必须有界，并在冷却时间结束后自动释放键，避免高基数缓存为每个键创建定时任务。
 * </p>
 */
public interface CacheRefreshWindow {

    /**
     * 尝试打开指定缓存键的刷新窗口。
     * @return 当前调用是否获得刷新资格
     */
    boolean tryOpen(String storageKey, Duration cooldown);

}
