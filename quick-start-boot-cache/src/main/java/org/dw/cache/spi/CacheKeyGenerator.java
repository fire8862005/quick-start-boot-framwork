package org.dw.cache.spi;

import java.util.Map;

/**
 * 生成缓存 Key 的 SPI。
 * 约定规范：{namespace}:{entity}:{id}:v{version}[#hash]
 */
public interface CacheKeyGenerator {

    /**
     * 生成标准 Key。
     *
     * @param namespace 业务命名空间，如 biz、app 名
     * @param entity    实体名称，如 User、Order
     * @param id        主键或唯一标识
     * @param version   版本号（可为空，为空则省略 v 段）
     * @param attrs     可选属性集合，用于 hash 附加段
     * @return 规范化的 Key
     */
    CacheKey generate(String namespace, String entity, String id, String version, Map<String, Object> attrs);

    /**
     * 将 CacheKey 对象格式化为最终用于存储的字符串 key。
     * 这个方法的实现必须与 generate 方法内部使用的格式化逻辑完全一致。
     */
    String format(CacheKey cacheKey);
}

