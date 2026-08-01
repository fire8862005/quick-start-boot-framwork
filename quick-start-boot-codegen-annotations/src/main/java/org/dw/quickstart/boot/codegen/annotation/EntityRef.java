package org.dw.quickstart.boot.codegen.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个只用于触发编译期生成实体字段引用常量的类型。
 * <p>
 * 处理器会读取目标类型的可读属性，并生成统一的字段名常量类。
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface EntityRef {

    /**
     * 需要生成字段引用常量的实体类型。
     */
    Class<?> value();

}
