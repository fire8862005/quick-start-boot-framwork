package quick.start.boot.common.orm.core.context;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.alibaba.ttl.TransmittableThreadLocal;

public class TTLContext {
    private static final TransmittableThreadLocal<Map<String, Object>> contextHolder =
            new TransmittableThreadLocal<>();

    private TTLContext() {
    } // 防止外部实例化

    // 获取当前线程的上下文映射
    private static Map<String, Object> getContextMap() {
        Map<String, Object> map = contextHolder.get();
        if (map == null) {
            map = new ConcurrentHashMap<>();
            contextHolder.set(map);
        }
        return map;
    }

    // 获取上下文中的数据
    public static <T> T get(String key) {
        Map<String, Object> contextMap = getContextMap();
        return (T) contextMap.get(key);
    }

    // 设置上下文中的数据
    public static void put(String key, Object value) {
        getContextMap().put(key, value);
    }

    // 检查上下文中是否包含某个键
    public static boolean containsKey(String key) {
        Map<String, Object> contextMap = getContextMap();
        return contextMap.containsKey(key);
    }

    // 移除上下文中的数据
    public static void remove(String key) {
        getContextMap().remove(key);
    }

    // 清空当前线程的上下文
    public static void clear() {
        contextHolder.remove();
    }
}
