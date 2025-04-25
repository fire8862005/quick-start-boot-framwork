package annotationProcessor.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 注解自动根据模板生成当前实体类的转换方法和默认的深拷贝方法。
 * 使用方法：将该注解打到任意需要转换的实体类上
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface AutoConvert {

    Class<?> toDO(); // 默认转换的目标类型
}