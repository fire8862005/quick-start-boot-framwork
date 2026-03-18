package org.dw.cache.sample.service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.cache.sample.model.SampleUserProfile;
import org.springframework.stereotype.Component;

/**
 * 示例用户仓储。
 * <p>
 * 这里故意使用内存 Map 模拟数据库，并记录加载次数，
 * 方便通过 sample 直接观察“缓存命中后是否还会回源”。
 */
@Component
public class SampleUserRepository {

    private final ConcurrentHashMap<Long, String> userNames = new ConcurrentHashMap<>();
    private final AtomicInteger syncLoadCount = new AtomicInteger();
    private final AtomicInteger asyncLoadCount = new AtomicInteger();
    private final AtomicInteger saveCount = new AtomicInteger();

    public SampleUserRepository() {
        userNames.put(1L, "alice");
        userNames.put(2L, "bob");
        userNames.put(3L, "carol");
    }

    public SampleUserProfile loadById(Long id) {
        syncLoadCount.incrementAndGet();
        String name = userNames.get(id);
        if (name == null) {
            return null;
        }
        return new SampleUserProfile(id, name, "repository-sync", Instant.now());
    }

    public CompletionStage<SampleUserProfile> loadByIdAsync(Long id) {
        return CompletableFuture.supplyAsync(() -> {
            asyncLoadCount.incrementAndGet();
            String name = userNames.get(id);
            if (name == null) {
                return null;
            }
            return new SampleUserProfile(id, name, "repository-async", Instant.now());
        });
    }

    public SampleUserProfile save(Long id, String name) {
        saveCount.incrementAndGet();
        userNames.put(id, name);
        return new SampleUserProfile(id, name, "repository-save", Instant.now());
    }

    public void delete(Long id) {
        userNames.remove(id);
    }

    public Map<String, Object> stats() {
        return Map.of(
                "syncLoadCount", syncLoadCount.get(),
                "asyncLoadCount", asyncLoadCount.get(),
                "saveCount", saveCount.get(),
                "knownUsers", userNames.size());
    }

    /**
     * 仅供测试使用：重置示例数据与计数器。
     */
    public void resetForTest() {
        userNames.clear();
        userNames.put(1L, "alice");
        userNames.put(2L, "bob");
        userNames.put(3L, "carol");
        syncLoadCount.set(0);
        asyncLoadCount.set(0);
        saveCount.set(0);
    }
}
