package quick.start.boot.core.aop.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import quick.start.boot.core.aop.aspect.TimeMeasuringAspect;

/**
 * 注解统计任意方法耗时 {@link TimeMeasuringAspect}
 * 使用方法：将该注解打到任意需要统计耗时的方法上
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface TimeMeasuring {

    String tag() default "";
}