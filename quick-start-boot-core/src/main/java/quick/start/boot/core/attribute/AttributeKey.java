package quick.start.boot.core.attribute;

import java.util.Objects;

/**
 * 通用属性键。
 * <p>
 * 参考 Netty 的 {@code AttributeKey} 设计，用一个稳定的键名绑定一个明确的值类型，
 * 让上下文读写过程尽量围绕“键本身”而不是散落的裸字符串展开。
 *
 * @param <T> 属性值类型
 */
public final class AttributeKey<T> {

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
    public static <T> AttributeKey<T> valueOf(String name, Class<T> type) {
        return new AttributeKey<>(name, type);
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
        return "AttributeKey[" + this.name + "]";
    }

}
