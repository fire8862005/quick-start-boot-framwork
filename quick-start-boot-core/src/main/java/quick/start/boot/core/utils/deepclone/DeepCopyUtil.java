package quick.start.boot.core.utils.deepclone;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

/**
 * @Author derek_smart
 * @Date 2024/6/3 16:01
 * @Description
 * <p>
 * 基于流 深拷贝
 * </p>
 * <p>
 * 使用了 try-with-resources 语句来确保
 * ByteArrayOutputStream、ObjectOutputStream、ByteArrayInputStream 和 ObjectInputStream
 * 等资源在使用后都能被正确关闭。 序列化仍然可能不是最快的深拷贝方法，但在没有第三方库的情况下，它是一个简单且通用的解决方案
 * </p>
 * @link <a href="https://juejin.cn/post/7376228069150883877">参考</a>
 */
public class DeepCopyUtil {

    @SuppressWarnings("unchecked")
    public static <T extends Serializable> T deepCopy(T object) {
        if (object == null) {
            return null;
        }

        // 使用 try-with-resources 确保资源被正确关闭
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream();
                ObjectOutputStream oos = new ObjectOutputStream(bos)) {
            // 将对象写入到字节流中
            oos.writeObject(object);
            oos.flush();

            // 从字节流中读取对象的拷贝
            try (ByteArrayInputStream bis = new ByteArrayInputStream(bos.toByteArray());
                    ObjectInputStream ois = new ObjectInputStream(bis)) {
                return (T) ois.readObject();
            }
        }
        catch (IOException | ClassNotFoundException e) {
            // 在这里可以根据需要对异常进行更细致的处理
            throw new RuntimeException("深拷贝失败", e);
        }
    }

}
