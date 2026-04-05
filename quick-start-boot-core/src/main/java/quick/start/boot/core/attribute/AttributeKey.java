package quick.start.boot.core.attribute;

import java.util.Objects;
import java.util.function.Function;

/**
 * 通用属性键。
 * <p>
 * 参考 Netty 的 {@code AttributeKey} 设计，用一个稳定的键名绑定一个明确的值类型，
 * 避免业务代码在不同位置反复书写裸字符串属性名，并把类型转换风险留到运行期。
 *
 * @param <T> 属性值类型
 */
public final class AttributeKey<T> {

    private final String name;

    private final Function<Object, T> converter;

    private AttributeKey(String name, Function<Object, T> converter) {
        this.name = Objects.requireNonNull(name, "name");
        this.converter = Objects.requireNonNull(converter, "converter");
    }

    /**
     * 创建一个基于目标类型强转的属性键。
     *
     * @param name 键名
     * @param type 属性值类型
     * @param <T> 值类型
     * @return 属性键
     */
    public static <T> AttributeKey<T> valueOf(String name, Class<T> type) {
        Objects.requireNonNull(type, "type");
        return new AttributeKey<>(name, value -> value == null ? null : type.cast(value));
    }

    /**
     * 创建一个基于自定义转换器的属性键。
     * <p>
     * 适用于 {@code Map<String, Object>} 这类运行期只能拿到原始类型的场景。
     *
     * @param name 键名
     * @param converter 自定义转换器
     * @param <T> 值类型
     * @return 属性键
     */
    public static <T> AttributeKey<T> valueOf(String name, Function<Object, T> converter) {
        return new AttributeKey<>(name, converter);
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
     * 把原始对象转换成目标类型。
     *
     * @param value 原始值
     * @return 转换后的结果
     */
    public T cast(Object value) {
        return this.converter.apply(value);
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
