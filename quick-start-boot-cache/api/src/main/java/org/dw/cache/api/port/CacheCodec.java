package org.dw.cache.api.port;

import org.dw.cache.api.model.CacheEntry;
import org.dw.cache.api.model.CacheValueType;

/**
 * 缓存编解码端口。
 */
public interface CacheCodec {

    byte[] encode(CacheEntry entry);

    CacheEntry decode(byte[] bytes, CacheValueType<?> valueType);

}
