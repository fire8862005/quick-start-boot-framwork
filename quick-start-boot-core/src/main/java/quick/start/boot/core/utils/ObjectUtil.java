package quick.start.boot.core.utils;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

public interface ObjectUtil {

    ConcurrentHashMap<Class<?>, Field[]> FIELD_MAP = new ConcurrentHashMap<>();

    static <T> T mergeNoNullVal(T origin, T _new) {
        Field[] fields = FIELD_MAP.computeIfAbsent(origin.getClass(), (c) -> {
            ArrayList<Field> fieldList = new ArrayList<>(Arrays.asList(c.getDeclaredFields()));
            while ((c = c.getSuperclass()) != Object.class) {
                fieldList.addAll(Arrays.asList(c.getDeclaredFields()));
            }
            for (Field f : fieldList) {
                f.setAccessible(true);
            }
            return fieldList.toArray(new Field[] {});
        });
        for (Field f : fields) {
            try {
                Object o = f.get(_new);
                if (o == null) {
                    f.set(_new, f.get(origin));
                }
            }
            catch (IllegalAccessException e) {
                throw new RuntimeException(e);
            }
        }
        return _new;
    }

    public static <T> T copyFields(Object origin, T _new, List<String> ignoreFields) {
        Class<?> originClass = origin.getClass();
        Class<?> newClass = _new.getClass();

        // 获取源对象的所有字段
        Field[] originFields = FIELD_MAP.computeIfAbsent(originClass, (c) -> {
            ArrayList<Field> fieldList = new ArrayList<>(Arrays.asList(c.getDeclaredFields()));
            while ((c = c.getSuperclass()) != Object.class) {
                fieldList.addAll(Arrays.asList(c.getDeclaredFields()));
            }
            for (Field f : fieldList) {
                f.setAccessible(true);
            }
            return fieldList.toArray(new Field[] {});
        });

        // 获取目标对象的所有字段
        Field[] newFields = FIELD_MAP.computeIfAbsent(newClass, (c) -> {
            ArrayList<Field> fieldList = new ArrayList<>(Arrays.asList(c.getDeclaredFields()));
            while ((c = c.getSuperclass()) != Object.class) {
                fieldList.addAll(Arrays.asList(c.getDeclaredFields()));
            }
            for (Field f : fieldList) {
                f.setAccessible(true);
            }
            return fieldList.toArray(new Field[] {});
        });

        // 复制字段值
        for (Field originField : originFields) {
            try {
                // 检查目标对象中是否存在同名字段
                Field newField = Arrays.stream(newFields)
                    .filter(f -> f.getName().equals(originField.getName()))
                    .findFirst()
                    .orElse(null);

                if (newField != null && !ignoreFields.contains(originField.getName())) {
                    // 如果目标对象中存在同名字段且不在忽略列表中，则复制值
                    newField.set(_new, originField.get(origin));
                }
            }
            catch (IllegalAccessException e) {
                throw new RuntimeException(e);
            }
        }

        return _new;
    }

}
