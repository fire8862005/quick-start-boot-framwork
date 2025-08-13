package quick.start.boot.core.utils.deepclone;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;
/**
 * @Author derek_smart
 * @Date 2024/6/3 16:01
 * @Description
 * <p> 基于Kryo 深拷贝
 * </p>
 * <p>Kryo是非常灵活的，它允许注册类和序列化器以获得更好的性能和更小的序列化大小。在上面的代码中，使用了默认设置，它适用于大多数情况。
 * 这种方法的优点是：
 * 性能：Kryo 是非常高效的序列化库，它提供了快速的深拷贝实现。
 * 线程安全：使用对象池来管理 Kryo 实例，避免了每次深拷贝都创建新实例的开销，并确保线程安全。
 * 灵活性：Kryo 允许注册类和自定义序列化器，可以进一步优化性能和兼容性。
 * 缺点包括：
 * 需要额外的依赖：项目中需要添加 Kryo 库。
 * 可能需要手动注册类：对于一些复杂的对象图，可能需要注册类以确保准确性。
 * 在使用 Kryo 时，还应该注意版本兼容性问题。如果正在序列化的对象将被存储或在网络上传输
 * ，那么当 Kryo 的版本改变时，可能需要考虑序列化格式的兼容性。对于仅在内存中进行深拷贝的用途，这通常不是问题。
 * </p>
 * @link <a href="https://juejin.cn/post/7376228069150883877">参考</a>
 */
public class KryoDeepCopyUtil {

    // Kryo实例不是线程安全的，请为每个线程创建一个实例，或者使用ThreadLocal。
    private static final ThreadLocal<Kryo> kryoThreadLocal = ThreadLocal.withInitial(() -> {
        Kryo kryo = new Kryo();
        // 配置Kryo实例
        kryo.setReferences(true);
        kryo.setRegistrationRequired(false);
        return kryo;
    });

    public static <T> T deepCopy(T original) {
        if (original == null) {
            return null;
        }
        Kryo kryo = kryoThreadLocal.get();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (Output output = new Output(baos)) {
            kryo.writeClassAndObject(output, original);
        }
        try (Input input = new Input(new ByteArrayInputStream(baos.toByteArray()))) {
            // noinspection unchecked
            return (T) kryo.readClassAndObject(input);
        }
    }
}
