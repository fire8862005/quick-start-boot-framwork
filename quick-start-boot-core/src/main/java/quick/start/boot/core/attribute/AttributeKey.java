package quick.start.boot.core.attribute;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 通用属性键。
 * <p>
 * 参考 Netty 的 {@code AttributeKey} 设计，用一个稳定的键名绑定一个明确的值类型，
 * 让上下文读写过程尽量围绕“键本身”而不是散落的裸字符串展开。
 * <p>
 * 这个实现采用全局注册表保证：
 * <ul>
 *     <li>同一个键名只会生成一个 {@code AttributeKey} 实例</li>
 *     <li>同名且同类型时返回同一个实例</li>
 *     <li>同名但不同类型时立即失败，避免把冲突留到运行时读取阶段才暴露</li>
 * </ul>
 *
 * @param <T> 属性值类型
 */
public final class AttributeKey<T> {

    private static final ConcurrentMap<String, AttributeKey<?>> REGISTRY = new ConcurrentHashMap<>();

    private final String name;

    private final Class<T> type;

    private AttributeKey(String name, Class<T> type) {
        this.name = Objects.requireNonNull(name, "name");
        this.type = Objects.requireNonNull(type, "type");
    }

    /**
     * 创建一个基于目标类型的属性键。
     *
     * @param name 键名
     * @param type 属性值类型
     * @param <T> 值类型
     * @return 属性键
     */
    @SuppressWarnings("unchecked")
    public static <T> AttributeKey<T> valueOf(String name, Class<T> type) {
        String normalizedName = normalizeName(name);
        Class<T> normalizedType = Objects.requireNonNull(type, "type");
        AttributeKey<?> existing = REGISTRY.get(normalizedName);
        if (existing != null) {
            verifyType(normalizedName, normalizedType, existing);
            return (AttributeKey<T>) existing;
        }
        AttributeKey<T> created = new AttributeKey<>(normalizedName, normalizedType);
        AttributeKey<?> raced = REGISTRY.putIfAbsent(normalizedName, created);
        if (raced == null) {
            return created;
        }
        verifyType(normalizedName, normalizedType, raced);
        return (AttributeKey<T>) raced;
    }

    /**
     * 获取键名。
     *
     * @return 键名
     */
    public String name() {
        return this.name;
    }

    /**
     * 获取属性值类型。
     *
     * @return 属性值类型
     */
    public Class<T> type() {
        return this.type;
    }

    /**
     * 把原始对象转换成目标类型。
     *
     * @param value 原始值
     * @return 转换后的结果
     */
    @SuppressWarnings("unchecked")
    public T cast(Object value) {
        if (value == null) {
            return null;
        }
        return this.type.cast(value);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof AttributeKey<?> attributeKey)) {
            return false;
        }
        return this.name.equals(attributeKey.name);
    }

    @Override
    public int hashCode() {
        return this.name.hashCode();
    }

    @Override
    public String toString() {
        return "AttributeKey[name=" + this.name + ", type=" + this.type.getName() + "]";
    }

    private static String normalizeName(String name) {
        String normalizedName = Objects.requireNonNull(name, "name").trim();
        if (normalizedName.isEmpty()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        return normalizedName;
    }

    private static void verifyType(String name, Class<?> requestedType, AttributeKey<?> existing) {
        if (!existing.type.equals(requestedType)) {
            throw new IllegalStateException("AttributeKey name conflict: " + name
                    + ", existingType=" + existing.type.getName()
                    + ", requestedType=" + requestedType.getName());
        }
    }

}
