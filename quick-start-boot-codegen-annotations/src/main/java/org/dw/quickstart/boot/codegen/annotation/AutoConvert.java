package org.dw.quickstart.boot.codegen.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个只用于触发编译期生成 MapStruct 转换器的类型。
 * <p>
 * 标记类本身不参与运行时逻辑，处理器会根据 source 与 target 生成独立的 Mapper 接口。
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface AutoConvert {

    /**
     * 转换源类型。
     */
    Class<?> source();

    /**
     * 转换目标类型。
     */
    Class<?> target();

}
