package quick.start.boot.core.aop.aspect;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.aop.annotation.TransactionalProcessor;
import quick.start.boot.core.aop.enums.BusinessMode;
import quick.start.boot.core.aop.enums.TransactionStatus;
import quick.start.boot.core.aop.support.UnifiedTransactionEvent;
import quick.start.boot.core.exception.BaseException;

@Slf4j
@Aspect
@Component
public class UnifiedTransactionProcessorAspect {

    @Resource
    private ApplicationEventPublisher eventPublisher;
    
    private final ExpressionParser expressionParser = new SpelExpressionParser();
    
    /**
     * 成功返回处理
     */
    @AfterReturning(pointcut = "@annotation(processor)", returning = "result")
    public void handleSuccess(JoinPoint joinPoint, Object result, TransactionalProcessor processor) {
        if (!shouldProcessSuccess(processor)) {
            return;
        }
        
        // 提取方法参数和额外参数
        Object[] methodArgs = joinPoint.getArgs();
        Map<String, Object> extraParams = extractExtraParams(processor.argsExtract(), joinPoint, result, null);
        
        // 发布成功事件
        UnifiedTransactionEvent event = new UnifiedTransactionEvent(
            joinPoint.getTarget(),
            TransactionStatus.SUCCESS,
            processor.successHandler(),
            processor.successMethod(),
            methodArgs,
            result,
            null,
            extraParams,
            processor.async(),
            processor.businessType()
        );
        
        eventPublisher.publishEvent(event);
        
        log.info("Transaction success event published for method: {}", joinPoint.getSignature().getName());
    }
    
    /**
     * 失败异常处理
     */
    @AfterThrowing(pointcut = "@annotation(processor)", throwing = "ex")
    public void handleFailure(JoinPoint joinPoint, Exception ex, TransactionalProcessor processor) {
        if (!shouldProcessFailure(processor, ex)) {
            return;
        }
        
        // 检查异常类型是否匹配
        if (!isExceptionMatch(ex, processor.rollbackFor())) {
            return;
        }
        
        // 提取方法参数和额外参数
        Object[] methodArgs = joinPoint.getArgs();
        Map<String, Object> extraParams = extractExtraParams(processor.argsExtract(), joinPoint, null, ex);
        
        // 发布失败事件
        UnifiedTransactionEvent event = new UnifiedTransactionEvent(
            joinPoint.getTarget(),
            TransactionStatus.FAILURE,
            processor.failureHandler(),
            processor.failureMethod(),
            methodArgs,
            null,
            ex,
            extraParams,
            processor.async(),
            processor.businessType()
        );
        
        eventPublisher.publishEvent(event);
        
        log.error("Transaction failure event published for method: {}, exception: {}", 
                 joinPoint.getSignature().getName(), ex.getMessage());
    }
    
    private boolean shouldProcessSuccess(TransactionalProcessor processor) {
        return processor.mode() == BusinessMode.BOTH ||
               processor.mode() == BusinessMode.SUCCESS_ONLY;
    }
    
    private boolean shouldProcessFailure(TransactionalProcessor processor, Exception ex) {
        if (processor.mode() == BusinessMode.SUCCESS_ONLY) {
            return false;
        }
        
        // 检查错误码是否匹配（如果是ServiceException）
        return isErrorCodeMatch(ex, processor.errorCodes());
    }
    
    private boolean isExceptionMatch(Exception thrownException, Class<? extends Exception>[] expectedExceptions) {
        return Arrays.stream(expectedExceptions)
                .anyMatch(expected -> expected.isInstance(thrownException));
    }
    
    private boolean isErrorCodeMatch(Exception ex, String[] errorCodes) {
        if (!(ex instanceof BaseException serviceException) || errorCodes.length == 0) {
            return true;
        }

        String actualErrorCode = serviceException.getErrorCode();
        
        return Arrays.asList(errorCodes).contains(actualErrorCode);
    }
    
    private Map<String, Object> extractExtraParams(String argsExtract, JoinPoint joinPoint, Object result, Exception ex) {
        Map<String, Object> params = new HashMap<>();
        
        if (StringUtils.hasText(argsExtract)) {
            try {
                EvaluationContext context = new StandardEvaluationContext();
                context.setVariable("args", joinPoint.getArgs());
                context.setVariable("method", joinPoint.getSignature().getName());
                context.setVariable("target", joinPoint.getTarget());
                context.setVariable("result", result);
                context.setVariable("exception", ex);
                
                Object spelResult = expressionParser.parseExpression(argsExtract).getValue(context);
                if (spelResult instanceof Map) {
                    params.putAll((Map<? extends String, ?>) spelResult);
                } else {
                    params.put("extracted", spelResult);
                }
            } catch (Exception e) {
                log.warn("Failed to extract params with SpEL: {}", argsExtract, e);
            }
        }
        
        // 添加默认参数
        params.putIfAbsent("methodName", joinPoint.getSignature().getName());
        params.putIfAbsent("className", joinPoint.getTarget().getClass().getSimpleName());
        params.putIfAbsent("timestamp", LocalDateTime.now());
        
        if (ex != null) {
            params.putIfAbsent("exceptionMessage", ex.getMessage());
            params.putIfAbsent("exceptionType", ex.getClass().getSimpleName());
        }
        
        if (result != null) {
            params.putIfAbsent("resultType", result.getClass().getSimpleName());
        }
        
        return params;
    }
}