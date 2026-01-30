package quick.start.boot.core.aop.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import quick.start.boot.core.enums.BusinessMode;

/**
 * 统一事务处理注解
 * 支持事务成功和失败的后续处理
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface TransactionalProcessor {
    
    /**
     * 成功处理器Bean名称
     */
    String successHandler() default "";

    /**
     * 成功处理器Class（强类型支持，优先于successHandler使用）
     */
    Class<?> successHandlerClass() default void.class;
    
    /**
     * 成功处理方法名称
     */
    String successMethod() default "handleSuccess";
    
    /**
     * 失败处理器Bean名称
     */
    String failureHandler() default "";

    /**
     * 失败处理器Class（强类型支持，优先于failureHandler使用）
     */
    Class<?> failureHandlerClass() default void.class;
    
    /**
     * 失败处理方法名称
     */
    String failureMethod() default "handleFailure";
    
    /**
     * 需要处理的异常类型（失败处理时使用）
     */
    Class<? extends Exception>[] rollbackFor() default { RuntimeException.class };
    
    /**
     * 需要触发失败处理的错误码（仅对ServiceException有效）
     */
    String[] errorCodes() default {};
    
    /**
     * 参数提取SpEL表达式
     */
    String argsExtract() default "";
    
    /**
     * 是否异步执行处理逻辑
     */
    boolean async() default true;
    
    /**
     * 业务类型标识，用于监控和日志
     */
    String businessType() default "";
    
    /**
     * 处理模式：BOTH-成功失败都处理, SUCCESS_ONLY-仅成功, FAILURE_ONLY-仅失败
     */
    BusinessMode mode() default BusinessMode.BOTH;

}
