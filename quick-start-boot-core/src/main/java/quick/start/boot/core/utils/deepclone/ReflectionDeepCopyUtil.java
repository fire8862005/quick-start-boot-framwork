package quick.start.boot.core.utils.deepclone;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * @Author derek_smart
 * @Date 2024/6/3 16:01
 * @Description
 * <p>
 * 基于反射深拷贝
 * </p>
 * <p>
 * 这个工具类使用了反射来遍历对象的所有字段，并为每个字段创建一个深拷贝。如果字段是基本类型或不可变类型（如 String），则直接复制值。如果字段是数组或其他对象，则递归地调用
 * deepCopyInternal 方法。 这种方法的优点是： 不需要为每个类编写拷贝构造函数或实现 Cloneable 接口。 代码更加通用，可以处理任意复杂的对象图。
 * 缺点是： 反射通常比直接的方法调用要慢，因此性能可能不如手动实现的深拷贝。 反射可能会破坏封装性，因为它允许访问私有字段。
 * 某些复杂的对象结构（如循环引用）可能需要特殊处理以避免无限递归。
 * 请注意，这个工具类是一个简化的示例，它可能不适用于所有情况，特别是在处理复杂的类层次结构或特殊类型（如代理对象、单例等）时。在生产环境中使用这种方法之前，需要进行充分的测试以确保它满足需求。
 * </p>
 * @link <a href="https://juejin.cn/post/7376228069150883877">参考</a>
 */
public class ReflectionDeepCopyUtil {

    private static final Map<Object, Object> copies = new HashMap<>();

    public static <T> T deepCopy(T original) {
        if (original == null) {
            return null;
        }
        copies.clear(); // 清空之前的拷贝记录
        return deepCopyInternal(original);
    }

    @SuppressWarnings("unchecked")
    private static <T> T deepCopyInternal(T original) {
        try {
            if (original instanceof Cloneable) {
                return (T) original.getClass().getMethod("clone").invoke(original);
            }
            else if (original.getClass().isArray()) {
                int length = Array.getLength(original);
                T copy = (T) Array.newInstance(original.getClass().getComponentType(), length);
                copies.put(original, copy);
                for (int i = 0; i < length; i++) {
                    Object element = Array.get(original, i);
                    Object elementCopy = copies.containsKey(element) ? copies.get(element) : deepCopyInternal(element);
                    Array.set(copy, i, elementCopy);
                }
                return copy;
            }
            else {
                Class<?> clazz = original.getClass();
                T copy = (T) clazz.newInstance();
                copies.put(original, copy);
                for (Field field : clazz.getDeclaredFields()) {
                    field.setAccessible(true);
                    Object fieldValue = field.get(original);
                    Object fieldValueCopy = copies.containsKey(fieldValue) ? copies.get(fieldValue)
                            : deepCopyInternal(fieldValue);
                    field.set(copy, fieldValueCopy);
                }
                return copy;
            }
        }
        catch (Exception e) {
            throw new RuntimeException("Deep copy failed", e);
        }
    }

}
