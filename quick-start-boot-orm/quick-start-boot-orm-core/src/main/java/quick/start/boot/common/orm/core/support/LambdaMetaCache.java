package quick.start.boot.common.orm.core.support;

import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.util.StringUtils;

public class LambdaMetaCache {
    private static final Map<ClassLoader, Map<Class<?>, Map<Integer, String>>>
            CLASSLOADER_CACHE = new WeakHashMap<>();

    public static <T> String getFieldName(SFunction<T, ?> func) {
        ClassLoader cl = func.getClass().getClassLoader();
        Class<?> funcClass = func.getClass();
        int hashCode = System.identityHashCode(func);

        return CLASSLOADER_CACHE
                .computeIfAbsent(cl, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(funcClass, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(hashCode, k -> resolveFieldName(func));
    }

    private static String resolveFieldName(Object func) {
        try {
            Method method = func.getClass().getDeclaredMethod("writeReplace");
            method.setAccessible(true);
            SerializedLambda lambda = (SerializedLambda) method.invoke(func);
            String methodName = lambda.getImplMethodName();
            
            if (methodName.startsWith("get")) {
                return StringUtils.uncapitalize(methodName.substring(3));
            } else if (methodName.startsWith("is")) {
                return StringUtils.uncapitalize(methodName.substring(2));
            }
            return methodName;
        } catch (Exception e) {
            throw new RuntimeException("Failed to resolve lambda", e);
        }
    }
}