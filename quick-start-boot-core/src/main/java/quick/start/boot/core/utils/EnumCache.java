package quick.start.boot.core.utils;

import quick.start.boot.core.enums.BaseEnum;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class EnumCache {

    public static final Map<Class<? extends Enum<?>>, Map<Object, Enum<?>>> CACHE_BY_VALUE = new ConcurrentHashMap<>();

    public static final Map<Class<? extends Enum<?>>, Enum<?>> DEFAULT_VALUE_CACHE = new ConcurrentHashMap<>();

    public static <E extends Enum<E> & BaseEnum<?>> void registerByValue(Class<E> clazz, E[] enumConstants) {
        registerByValue(clazz, enumConstants, null);
    }

    public static <E extends Enum<E> & BaseEnum<?>> void registerByValue(Class<E> clazz, E[] enumConstants,
            E defaultEnum) {
        if (CACHE_BY_VALUE.containsKey(clazz)) {
            return;
        }

        Map<Object, Enum<?>> map = new ConcurrentHashMap<>();
        for (E e : enumConstants) {
            Object value = e.getValue();
            if (map.containsKey(value)) {
                throw new IllegalArgumentException("Duplicate value " + value + " in enum " + clazz.getSimpleName());
            }
            map.put(value, e);
        }
        CACHE_BY_VALUE.put(clazz, map);

        if (defaultEnum != null) {
            DEFAULT_VALUE_CACHE.put(clazz, defaultEnum);
        }
    }

}
