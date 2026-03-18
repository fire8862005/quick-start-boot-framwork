package org.dw.cache.sample.model;

import java.time.Instant;

/**
 * 示例用户档案。
 * <p>
 * 用于演示注解式缓存的“同步读取、异步读取、写缓存、删缓存”链路。
 */
public record SampleUserProfile(
        Long id,
        String name,
        String source,
        Instant updatedAt) {
}
