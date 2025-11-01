package quick.start.boot.core.aop.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 异常补偿处理注解
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ExceptionCompensate {
    
    /**
     * 需要处理的异常类型
     */
    Class<? extends Exception>[] value() default { RuntimeException.class };
    
    /**
     * 补偿处理器Bean名称
     */
    String compensator() default "";
    
    /**
     * 补偿方法名称
     */
    String compensateMethod() default "handleException";
    
    /**
     * 是否异步执行补偿
     */
    boolean async() default true;
    
    /**
     * 异常参数提取SpEL表达式
     */
    String argsExtract() default "";
}