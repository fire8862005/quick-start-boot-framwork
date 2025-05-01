package quick.start.boot.common.orm.core.utils;


import java.lang.annotation.Annotation;
import java.lang.reflect.Array;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.classgraph.ClassGraph;
import io.github.classgraph.ClassInfo;
import io.github.classgraph.ScanResult;

public interface ClassUtil {

    @SuppressWarnings("unchecked")
    static <T> Class<T> getActualType(Object object, Class<?> parametrizedSuperclass, String typeParamName) {

        final Class<?> thisClass = object.getClass();
        Class<?> currentClass = thisClass;
        for (; ; ) {

            if (currentClass.getSuperclass() == parametrizedSuperclass) {
                int typeParamIndex = -1;
                TypeVariable<?>[] typeParams = currentClass.getSuperclass().getTypeParameters();
                for (int i = 0; i < typeParams.length; i++) {
                    if (typeParamName.equals(typeParams[i].getName())) {
                        typeParamIndex = i;
                        break;
                    }
                }

                if (typeParamIndex < 0) {
                    throw new IllegalStateException(
                            "unknown type parameter '" + typeParamName + "': " + parametrizedSuperclass);
                }

                Type genericSuperType = currentClass.getGenericSuperclass();
                if (!(genericSuperType instanceof ParameterizedType)) {
                    return (Class<T>) Object.class;
                }

                Type[] actualTypeParams = ((ParameterizedType) genericSuperType).getActualTypeArguments();

                Type actualTypeParam = actualTypeParams[typeParamIndex];
                if (actualTypeParam instanceof ParameterizedType) {
                    actualTypeParam = ((ParameterizedType) actualTypeParam).getRawType();
                }
                if (actualTypeParam instanceof Class) {
                    return (Class<T>) actualTypeParam;
                }
                if (actualTypeParam instanceof GenericArrayType) {
                    Type componentType = ((GenericArrayType) actualTypeParam).getGenericComponentType();
                    if (componentType instanceof ParameterizedType) {
                        componentType = ((ParameterizedType) componentType).getRawType();
                    }
                    if (componentType instanceof Class) {
                        return (Class<T>) Array.newInstance((Class<?>) componentType, 0).getClass();
                    }
                }
                if (actualTypeParam instanceof TypeVariable<?>) {
                    TypeVariable<?> v = (TypeVariable<?>) actualTypeParam;
                    // Resolved type parameter points to another type parameter.
                    if (!(v.getGenericDeclaration() instanceof Class)) {
                        return (Class<T>) Object.class;
                    }

                    currentClass = thisClass;
                    parametrizedSuperclass = (Class<?>) v.getGenericDeclaration();
                    typeParamName = v.getName();
                    if (parametrizedSuperclass.isAssignableFrom(thisClass)) {
                        continue;
                    }
                    return (Class<T>) Object.class;
                }

                return fail(thisClass, typeParamName);
            }
            currentClass = currentClass.getSuperclass();
            if (currentClass == null) {
                return fail(thisClass, typeParamName);
            }
        }
    }

    static <T> Class<T> fail(Class<?> type, String typeParamName) {
        throw new IllegalStateException(
                "cannot determine the type of the type parameter '" + typeParamName + "': " + type);
    }

    /**
     * 扫描指定路径下所有类定义的集合
     *
     * @param packageName-扫描包路径，可以有多个，以逗号隔开
     * @return 类定义的集合
     */
    public static Set<Class<?>> scanClassDefinations(String... packageName) {
        try (ScanResult scanResult
                     = new ClassGraph()
                .acceptPackages(packageName)
                .enableClassInfo().scan()) {
            return scanResult.getAllClasses().stream().map(ClassInfo::loadClass).collect(Collectors.toSet());

        }
    }

    /**
     * 扫描指定路径下所有具有指定注解的类定义的集合
     *
     * @param annotation-指定注解
     * @param packageName-扫描包路径，可以有多个，以逗号隔开
     * @return 所有具有指定注解的类定义的集合
     */
    public static Set<Class<?>> scanClassDefinationsByAnnotation(Class<? extends Annotation> annotation
            , String... packageName) {
        try (ScanResult scanResult
                     = new ClassGraph()
                .acceptPackages(packageName)
                .enableClassInfo()
                .enableAnnotationInfo().scan()) {
            return scanResult.getClassesWithAnnotation(annotation)
                    .stream().map(ClassInfo::loadClass).collect(Collectors.toSet());

        }
    }

    /**
     * 扫描指定路径下所有具有指定注解的类定义的集合
     *
     * @param simpleClassName-简单类名
     * @param packageName-扫描包路径，可以有多个，以逗号隔开
     * @return 所有具有指定注解的类定义的集合
     */
    public static List<Class<?>> scanClassDefinationsBySimpleClassName(String simpleClassName
            , String... packageName) {
        try (ScanResult scanResult
                     = new ClassGraph()
                .acceptPackages(packageName)
                .enableClassInfo()
                .scan()) {
            return scanResult.getAllClasses()
                    .stream()
                    .filter(classInfo -> classInfo.getSimpleName().equals(simpleClassName))
                    .map(ClassInfo::loadClass).collect(Collectors.toList());

        }
    }

}
