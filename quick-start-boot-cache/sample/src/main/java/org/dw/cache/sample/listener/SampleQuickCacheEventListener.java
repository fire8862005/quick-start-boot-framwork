package org.dw.cache.sample.listener;

import org.dw.cache.api.model.QuickCacheEvent;
import org.dw.cache.sample.service.SampleCacheEventStore;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 示例缓存事件监听器。
 * <p>
 * 用于把 starter 发布的 `QuickCacheEvent` 转存到 sample 自己的可观察状态中。
 */
@Component
public class SampleQuickCacheEventListener {

    private final SampleCacheEventStore sampleCacheEventStore;

    public SampleQuickCacheEventListener(SampleCacheEventStore sampleCacheEventStore) {
        this.sampleCacheEventStore = sampleCacheEventStore;
    }

    @EventListener
    public void onQuickCacheEvent(QuickCacheEvent event) {
        sampleCacheEventStore.record(event);
    }

}
