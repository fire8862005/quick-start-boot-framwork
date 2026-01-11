package annotationProcessor.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记一个空的桥接类，其父类必须是 Protobuf 生成的包含 oneof payload 的 Message 类。
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface ProtobufEnvelope {
    String value();
}