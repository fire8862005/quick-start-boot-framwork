package org.dw.quickstart.boot.codegen.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个只用于触发编译期生成 MapStruct 深拷贝转换器的类型。
 * <p>
 * 标记类本身不参与运行时逻辑，处理器会根据指定类型生成 DeepClone Mapper 接口。
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface DeepCloneConvert {

    /**
     * 需要生成深拷贝转换器的类型。
     */
    Class<?> value();

}
