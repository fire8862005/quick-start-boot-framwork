package org.dw.cache.core.metadata;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.cache.api.exception.CacheConfigurationException;
import org.dw.cache.api.model.CacheKey;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.ast.BooleanLiteral;
import org.springframework.expression.spel.ast.Literal;
import org.springframework.expression.spel.standard.SpelExpression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

/**
 * SpEL 求值器。
 */
public class SpelValueEvaluator {

    private final ExpressionParser parser = new SpelExpressionParser();

    private final DefaultParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    private final ConcurrentHashMap<String, Expression> expressionCache = new ConcurrentHashMap<>();

    /**
     * 启动阶段只解析表达式语法，不执行依赖运行时参数的求值。
     */
    public void validate(CacheOperationDescriptor descriptor) {
        parseIfPresent(descriptor.keyExpression(), descriptor);
        validateBooleanExpression(descriptor.conditionExpression(), "condition", descriptor);
        validateBooleanExpression(descriptor.unlessExpression(), "unless", descriptor);
    }

    private Expression parseIfPresent(String expression, CacheOperationDescriptor descriptor) {
        if (expression == null || expression.isBlank()) {
            return null;
        }
        try {
            return expressionCache.computeIfAbsent(expression, parser::parseExpression);
        }
        catch (RuntimeException failure) {
            throw new CacheConfigurationException("缓存表达式解析失败", failure,
                    Map.of("method", descriptor.method().toGenericString(), "expression", expression));
        }
    }

    private void validateBooleanExpression(String expression, String fieldName, CacheOperationDescriptor descriptor) {
        Expression parsed = parseIfPresent(expression, descriptor);
        if (parsed instanceof SpelExpression spelExpression && spelExpression.getAST() instanceof Literal literal
                && !(literal instanceof BooleanLiteral)) {
            throw new CacheConfigurationException("缓存条件表达式必须返回 Boolean 类型: " + fieldName, null,
                    Map.of("method", descriptor.method().toGenericString(), "expression", expression));
        }
    }

    public boolean evaluateCondition(CacheOperationDescriptor descriptor, Method method, Object[] args) {
        EvaluationContext context = buildContext(method, args, null);
        return evaluateBoolean(context, descriptor.conditionExpression(), "condition", true, descriptor);
    }

    public ResolvedCacheOperation resolveWithResult(CacheOperationDescriptor descriptor, Method method, Object[] args,
            Object result) {
        EvaluationContext context = buildContext(method, args, result);
        String entryKey = evaluateString(context, descriptor.keyExpression(), "key", descriptor);
        return new ResolvedCacheOperation(descriptor, method.getDeclaringClass().getName() + "#" + method.getName(),
                new CacheKey(descriptor.cacheName(), entryKey), descriptor.policyName(), descriptor.returnStyle(),
                descriptor.valueType(), true, false);
    }

    public ResolvedCacheOperation resolve(CacheOperationDescriptor descriptor, Method method, Object[] args,
            Object result) {
        EvaluationContext context = buildContext(method, args, result);
        String entryKey = evaluateString(context, descriptor.keyExpression(), "key", descriptor);
        boolean conditionMatched = evaluateBoolean(context, descriptor.conditionExpression(), "condition", true,
                descriptor);
        return new ResolvedCacheOperation(descriptor, method.getDeclaringClass().getName() + "#" + method.getName(),
                new CacheKey(descriptor.cacheName(), entryKey), descriptor.policyName(), descriptor.returnStyle(),
                descriptor.valueType(), conditionMatched, false);
    }

    public boolean shouldWriteToCache(ResolvedCacheOperation resolved, Method method, Object[] args, Object result) {
        EvaluationContext context = buildContext(method, args, result);
        return !evaluateBoolean(context, resolved.descriptor().unlessExpression(), "unless", false,
                resolved.descriptor());
    }

    private EvaluationContext buildContext(Method method, Object[] args, Object result) {
        StandardEvaluationContext context = new StandardEvaluationContext();
        String[] parameterNames = parameterNameDiscoverer.getParameterNames(method);
        if (parameterNames != null) {
            for (int i = 0; i < parameterNames.length && i < args.length; i++) {
                context.setVariable(parameterNames[i], args[i]);
            }
        }
        for (int i = 0; i < args.length; i++) {
            context.setVariable("p" + i, args[i]);
            context.setVariable("a" + i, args[i]);
        }
        context.setVariable("args", args);
        if (result != null) {
            context.setVariable("result", result);
        }
        return context;
    }

    private boolean evaluateBoolean(EvaluationContext context, String expression, String fieldName,
            boolean defaultValue, CacheOperationDescriptor descriptor) {
        if (expression == null || expression.isBlank()) {
            return defaultValue;
        }
        Object value = evaluate(context, expression, descriptor);
        if (!(value instanceof Boolean booleanValue)) {
            throw new CacheConfigurationException("缓存条件表达式必须返回 Boolean 类型: " + fieldName, null,
                    Map.of("method", descriptor.method().toGenericString(), "expression", expression, "actualType",
                            value == null ? "null" : value.getClass().getName()));
        }
        return booleanValue;
    }

    private String evaluateString(EvaluationContext context, String expression, String fieldName,
            CacheOperationDescriptor descriptor) {
        Object value = evaluate(context, expression, descriptor);
        if (value == null) {
            throw new CacheConfigurationException("缓存表达式返回 null: " + fieldName, null,
                    Map.of("method", descriptor.method().toGenericString(), "expression", expression));
        }
        return String.valueOf(value);
    }

    private Object evaluate(EvaluationContext context, String expression, CacheOperationDescriptor descriptor) {
        try {
            return expressionCache.computeIfAbsent(expression, parser::parseExpression).getValue(context);
        }
        catch (RuntimeException runtimeException) {
            throw new CacheConfigurationException("缓存表达式解析失败", runtimeException,
                    Map.of("method", descriptor.method().toGenericString(), "expression", expression));
        }
    }

}
