package org.dw.cache.spi;

/**
 * 缓存值序列化 SPI。
 */
public interface CacheSerializer {

    <T> byte[] serialize(T value);

    <T> T deserialize(byte[] bytes, Class<T> type);
}

