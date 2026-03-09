package quick.start.boot.core.aop.aspect;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.aspectj.lang.JoinPoint;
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
import quick.start.boot.core.aop.annotation.ExceptionCompensate;
import quick.start.boot.core.constant.UnifiedTransactionConstants;
import quick.start.boot.core.enums.TransactionStatus;
import quick.start.boot.core.support.UnifiedTransactionEvent;

@Slf4j
@Aspect
@Component
public class GenericExceptionCompensateAspect {

    @Resource
    private ApplicationEventPublisher eventPublisher;

    private final ExpressionParser expressionParser = new SpelExpressionParser();

    /**
     * 拦截所有带有 @ExceptionCompensate 注解的方法
     */
    @AfterThrowing(pointcut = "@annotation(exceptionCompensate)", throwing = "ex")
    public void handleException(JoinPoint joinPoint, Exception ex,
                                ExceptionCompensate exceptionCompensate) {

        // 检查异常类型是否匹配
        if (!isExceptionMatch(ex, exceptionCompensate.value())) {
            return;
        }

        // 提取方法参数和额外参数
        Object[] methodArgs = joinPoint.getArgs();
        Map<String, Object> extraParams = extractExtraParams(exceptionCompensate.argsExtract(),
                joinPoint, ex);

        // 将 @ExceptionCompensate 映射到统一事务失败分支
        UnifiedTransactionEvent event = new UnifiedTransactionEvent(
                joinPoint.getTarget(),
                TransactionStatus.FAILURE,
                exceptionCompensate.compensator(),
                exceptionCompensate.compensateMethod(),
                methodArgs,
                null,
                ex,
                extraParams,
                exceptionCompensate.async(),
                UnifiedTransactionConstants.EXCEPTION_COMPENSATE_COMPAT_MODE
        );

        eventPublisher.publishEvent(event);
    }

    private boolean isExceptionMatch(Exception thrownException, Class<? extends Exception>[] expectedExceptions) {
        return Arrays.stream(expectedExceptions)
                .anyMatch(expected -> expected.isInstance(thrownException));
    }

    private Map<String, Object> extractExtraParams(String argsExtract, JoinPoint joinPoint, Exception ex) {
        Map<String, Object> params = new HashMap<>();

        if (StringUtils.hasText(argsExtract)) {
            try {
                EvaluationContext context = new StandardEvaluationContext();
                context.setVariable("args", joinPoint.getArgs());
                context.setVariable("method", joinPoint.getSignature().getName());
                context.setVariable("exception", ex);
                context.setVariable("target", joinPoint.getTarget());

                Object result = expressionParser.parseExpression(argsExtract).getValue(context);
                if (result instanceof Map) {
                    params.putAll((Map<? extends String, ?>) result);
                } else {
                    params.put(UnifiedTransactionConstants.EXTRA_PARAM_EXTRACTED, result);
                }
            } catch (Exception e) {
                log.warn("Failed to extract params with SpEL: {}", argsExtract, e);
            }
        }

        // 添加默认参数
        params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_METHOD_NAME, joinPoint.getSignature().getName());
        params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_CLASS_NAME, joinPoint.getTarget().getClass().getSimpleName());
        params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_EXCEPTION_MESSAGE, ex.getMessage());
        params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_TIMESTAMP, LocalDateTime.now());

        return params;
    }
}
