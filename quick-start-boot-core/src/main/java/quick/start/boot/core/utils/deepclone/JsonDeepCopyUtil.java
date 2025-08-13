package quick.start.boot.core.utils.deepclone;

import com.fasterxml.jackson.databind.ObjectMapper;
/**
 * @Author derek_smart
 * @Date 2024/6/3 16:01
 * @Description
 * <p> 基于jackson深拷贝
 * </p>
 * <p>这种方法的优点是：
 * 实现简单，不需要为每个类编写特定的拷贝逻辑。
 * 通用性强，可以处理任何可以被序列化为JSON的对象。
 * 缺点包括：
 * 性能：由于涉及到序列化和反序列化的过程，性能上可能不如直接使用拷贝构造函数或者Cloneable接口。
 * 类型信息：泛型和某些复杂的类型信息在序列化过程中可能会丢失或者不正确，需要额外的处理。
 * 异常处理：需要处理序列化和反序列化过程中可能抛出的异常。
 * 请注意，这个方法要求所有需要深拷贝的对象以及它们引用的对象都必须是可序列化的。
 * 此外，由于JSON是一个文本格式，所以这种方法可能不适合对性能要求很高的场景。在使用之前，应该根据具体情况权衡其优缺点。
 * </p>
 * @link <a href="https://juejin.cn/post/7376228069150883877">参考</a>
 */
public class JsonDeepCopyUtil {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    public static <T> T deepCopy(T original, Class<T> clazz) {
        if (original == null) {
            return null;
        }
        try {
            // 将对象序列化为JSON字符串
            String json = objectMapper.writeValueAsString(original);
            // 将JSON字符串反序列化为新对象
            return objectMapper.readValue(json, clazz);
        } catch (Exception e) {
            throw new RuntimeException("无法进行深拷贝", e);
        }
    }
}
