package org.dw.cache.api.model;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.util.Objects;

/**
 * 完整描述缓存值的运行时类型。
 * <p>
 * 该类型保留泛型参数，避免集合和映射在反序列化后退化为无类型结构。
 *
 * @param <T> 缓存值类型
 */
public abstract class CacheValueType<T> {

    private final Type type;

    private final Class<?> rawType;

    protected CacheValueType() {
        Type genericSuperclass = getClass().getGenericSuperclass();
        if (!(genericSuperclass instanceof ParameterizedType parameterizedType)) {
            throw new IllegalStateException("必须通过匿名子类保留缓存值泛型信息");
        }
        this.type = parameterizedType.getActualTypeArguments()[0];
        this.rawType = resolveRawType(type);
    }

    private CacheValueType(Type type) {
        this.type = Objects.requireNonNull(type, "缓存值类型不能为空");
        this.rawType = resolveRawType(type);
    }

    public static <T> CacheValueType<T> of(Class<T> type) {
        return new SimpleCacheValueType<>(type);
    }

    public static CacheValueType<?> of(Type type) {
        return new SimpleCacheValueType<>(type);
    }

    public final Type type() {
        return type;
    }

    public final Class<?> rawType() {
        return rawType;
    }

    private static Class<?> resolveRawType(Type type) {
        if (type instanceof Class<?> rawClass) {
            return rawClass;
        }
        if (type instanceof ParameterizedType parameterizedType
                && parameterizedType.getRawType() instanceof Class<?> rawClass) {
            return rawClass;
        }
        if (type instanceof GenericArrayType genericArrayType) {
            return java.lang.reflect.Array.newInstance(resolveRawType(genericArrayType.getGenericComponentType()), 0)
                .getClass();
        }
        if (type instanceof WildcardType wildcardType && wildcardType.getUpperBounds().length > 0) {
            return resolveRawType(wildcardType.getUpperBounds()[0]);
        }
        if (type instanceof TypeVariable<?> typeVariable && typeVariable.getBounds().length > 0) {
            return resolveRawType(typeVariable.getBounds()[0]);
        }
        throw new IllegalArgumentException("无法解析缓存值原始类型: " + type.getTypeName());
    }

    private static final class SimpleCacheValueType<T> extends CacheValueType<T> {

        private SimpleCacheValueType(Type type) {
            super(type);
        }

    }

}
