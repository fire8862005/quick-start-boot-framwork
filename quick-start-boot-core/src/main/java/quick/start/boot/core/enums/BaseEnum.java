package quick.start.boot.core.enums;

import quick.start.boot.core.utils.EnumCache;

import java.util.Map;

public interface BaseEnum<T> {

    T getValue();

    /**
     * 根据 value 值查找对应的枚举实例（找不到抛异常）
     */
    static <T, E extends Enum<E> & BaseEnum<T>> E from(Class<E> eClass, T value) {
        E result = findFromCache(eClass, value);
        if (result == null) {
            throw new RuntimeException("Cannot convert " + value + " to " + eClass.getSimpleName());
        }
        return result;
    }

    /**
     * 根据 value 值查找对应的枚举实例（找不到返回手动传入的默认值）
     */
    static <T, E extends Enum<E> & BaseEnum<T>> E fromOrDefault(Class<E> eClass, T value, E defaultValue) {
        E result = findFromCache(eClass, value);
        return result != null ? result : defaultValue;
    }

    /**
     * 根据 value 值查找对应的枚举实例（找不到自动返回静态块注册的默认值）
     */
    static <T, E extends Enum<E> & BaseEnum<T>> E fromOrDefault(Class<E> eClass, T value) {
        E result = findFromCache(eClass, value);
        if (result == null) {
            // 自动从默认值缓存中获取
            @SuppressWarnings("unchecked")
            E defaultResult = (E) EnumCache.DEFAULT_VALUE_CACHE.get(eClass);
            return defaultResult;
        }
        return result;
    }

    /**
     * 内部公共查找逻辑：从缓存 Map 中 O(1) 获取
     */
    @SuppressWarnings("unchecked")
    private static <T, E extends Enum<E> & BaseEnum<T>> E findFromCache(Class<E> eClass, T value) {
        // 核心改动：如果 value 为 null，直接返回 null，交由上层逻辑处理（返回默认值或抛异常）
        if (value == null) {
            return null;
        }

        Map<Object, Enum<?>> cacheMap = EnumCache.CACHE_BY_VALUE.get(eClass);
        if (cacheMap == null) {
            try {
                Class.forName(eClass.getName());
            }
            catch (ClassNotFoundException e) {
                return null;
            }
            cacheMap = EnumCache.CACHE_BY_VALUE.get(eClass);
        }
        return cacheMap != null ? (E) cacheMap.get(value) : null;
    }

}
