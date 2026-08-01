package org.dw.quickstart.boot.codegen.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个只用于触发编译期生成的类型。
 * <p>
 * 处理器会根据指定的 protobuf envelope 类型生成 payload 提取器，标记类本身不参与运行时逻辑。
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface GenerateProtobufPayloadExtractor {

    /**
     * 包含 oneof payload 字段的 protobuf envelope 类型。
     */
    Class<?> value();

}
