package quick.start.boot.core.aop.aspect;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.aop.annotation.TransactionalProcessor;
import quick.start.boot.core.constant.UnifiedTransactionConstants;
import quick.start.boot.core.enums.BusinessMode;
import quick.start.boot.core.enums.TransactionStatus;
import quick.start.boot.core.exception.BaseException;
import quick.start.boot.core.support.UnifiedTransactionEvent;

@Slf4j
@Aspect
@Component
public class UnifiedTransactionProcessorAspect {

    @Resource
    private ApplicationContext applicationContext;

    @Resource
    private ApplicationEventPublisher eventPublisher;
    
    private final ExpressionParser expressionParser = new SpelExpressionParser();
    private final Map<String, Expression> expressionCache = new ConcurrentHashMap<>();
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();
    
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
        // 【分布式一致性风险提示】：
        // 当前采用 Spring ApplicationEvent (JVM 进程内内存事件)。在分布式或集群部署环境下，
        // 若当前节点宕机或重启，尚未执行的后续处理器逻辑将丢失，无法保证事务的最终一致性。
        //
        // 【建议分布式解决方案】：
        // 1. MQ 模式：集成 Pulsar/RabbitMQ。
        //    - 原子性保障：为确保 DB 事务与 MQ 发送的原子性，必须配合“本地消息表”使用（方案 2），
        //      或者将 MQ 发送逻辑置于 TransactionSynchronization 的 AFTER_COMMIT 钩子函数中（依然
        //         //      在 @AfterReturning 中发布 Spring Event，但在监听器中使用
        //         //      @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)）。
        // 2. 事务外匣模式 (Transactional Outbox)：
        //    - 核心思路：利用数据库 ACID 特性，将“业务操作”与“待处理任务记录”存入同一本地事务的消息表中（
        //         //    在同一个 @Transactional 事务中，既操作业务表，又往一张 local_message_table 插入一条记录。）。
        //    - 任务补偿与分发：由分布式调度工具（如 XXL-JOB）定期扫描消息表。由于其仅能扫出“已提交”的数据，
        //      天然保证了业务事务已成功。随后由调度器调用处理器执行或发送至 MQ。
        UnifiedTransactionEvent event = new UnifiedTransactionEvent(
            joinPoint.getTarget(),
            TransactionStatus.SUCCESS,
            resolveHandlerBean(processor.successHandler(), processor.successHandlerClass()),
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
        // 【分布式一致性风险提示】：
        // 当前采用 Spring ApplicationEvent (JVM 进程内内存事件)。在分布式或集群部署环境下，
        // 若当前节点宕机或重启，尚未执行的后续处理器逻辑将丢失，无法保证事务的最终一致性。
        //
        // 【建议分布式解决方案】：
        // 1. MQ 模式：集成 Pulsar/RabbitMQ。
        //    - 原子性保障：为确保 DB 事务与 MQ 发送的原子性，必须配合“本地消息表”使用（方案 2），
        //      或者将 MQ 发送逻辑置于 TransactionSynchronization 的 AFTER_COMMIT 钩子函数中（依然
        //      在 @AfterReturning 中发布 Spring Event，但在监听器中使用
        //      @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)）。
        // 2. 事务外匣模式 (Transactional Outbox)：
        //    - 核心思路：利用数据库 ACID 特性，将“业务操作”与“待处理任务记录”存入同一本地事务的消息表中（
        //    在同一个 @Transactional 事务中，既操作业务表，又往一张 local_message_table 插入一条记录。）。
        //    - 任务补偿与分发：由分布式调度工具（如 XXL-JOB）定期扫描消息表。由于其仅能扫出“已提交”的数据，
        //      天然保证了业务事务已成功。随后由调度器调用处理器执行或发送至 MQ。
        UnifiedTransactionEvent event = new UnifiedTransactionEvent(
            joinPoint.getTarget(),
            TransactionStatus.FAILURE,
            resolveHandlerBean(processor.failureHandler(), processor.failureHandlerClass()),
            processor.failureMethod(),
            methodArgs,
            null,
            ex,
            extraParams,
            processor.async(),
            processor.businessType()
        );
        // 发布事件
        eventPublisher.publishEvent(event);
        
        log.warn("Transaction failure event published for method: {}, exception: {}",
                 joinPoint.getSignature().getName(), ex.getMessage());
    }
    
    private String resolveHandlerBean(String handlerName, Class<?> handlerClass) {
        if (handlerClass != null && handlerClass != void.class) {
            String[] beanNames = applicationContext.getBeanNamesForType(handlerClass);
            if (beanNames.length > 0) {
                return beanNames[0];
            }
            log.warn("No bean found for class: {}", handlerClass.getName());
        }
        return handlerName;
    }
    
    private boolean shouldProcessSuccess(TransactionalProcessor processor) {
        if (processor.mode() == BusinessMode.FAILURE_ONLY) {
            return false;
        }

        // 易用性优化：仅配置失败处理器时，默认按 FAILURE_ONLY 行为处理
        if (processor.mode() == BusinessMode.BOTH
                && !hasSuccessHandler(processor)
                && hasFailureHandler(processor)) {
            return false;
        }

        return true;
    }
    
    private boolean shouldProcessFailure(TransactionalProcessor processor, Exception ex) {
        if (processor.mode() == BusinessMode.SUCCESS_ONLY) {
            return false;
        }
        
        // 检查错误码是否匹配（如果是ServiceException）
        return isErrorCodeMatch(ex, processor.errorCodes());
    }

    private boolean hasSuccessHandler(TransactionalProcessor processor) {
        return StringUtils.hasText(processor.successHandler())
                || (processor.successHandlerClass() != null && processor.successHandlerClass() != void.class);
    }

    private boolean hasFailureHandler(TransactionalProcessor processor) {
        return StringUtils.hasText(processor.failureHandler())
                || (processor.failureHandlerClass() != null && processor.failureHandlerClass() != void.class);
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
                MethodSignature signature = (MethodSignature) joinPoint.getSignature();
                Method method = signature.getMethod();
                
                // 使用 MethodBasedEvaluationContext 以支持通过参数名访问变量
                EvaluationContext context = new MethodBasedEvaluationContext(
                    joinPoint.getTarget(), method, joinPoint.getArgs(), parameterNameDiscoverer);
                
                context.setVariable("result", result);
                context.setVariable("exception", ex);
                
                // 缓存编译后的表达式以提高性能
                Expression expression = expressionCache.computeIfAbsent(argsExtract, expressionParser::parseExpression);
                Object spelResult = expression.getValue(context);
                
                if (spelResult instanceof Map) {
                    params.putAll((Map<? extends String, ?>) spelResult);
                } else {
                    params.put(UnifiedTransactionConstants.EXTRA_PARAM_EXTRACTED, spelResult);
                }
            } catch (Exception e) {
                log.warn("Failed to extract params with SpEL: {}", argsExtract, e);
            }
        }
        
        // 添加默认参数
        params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_METHOD_NAME, joinPoint.getSignature().getName());
        params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_CLASS_NAME, joinPoint.getTarget().getClass().getSimpleName());
        params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_TIMESTAMP, LocalDateTime.now());
        
        if (ex != null) {
            params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_EXCEPTION_MESSAGE, ex.getMessage());
            params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_EXCEPTION_TYPE, ex.getClass().getSimpleName());
        }
        
        if (result != null) {
            params.putIfAbsent(UnifiedTransactionConstants.EXTRA_PARAM_RESULT_TYPE, result.getClass().getSimpleName());
        }
        
        return params;
    }
}
