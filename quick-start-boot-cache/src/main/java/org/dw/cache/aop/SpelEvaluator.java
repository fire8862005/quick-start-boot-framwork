package org.dw.cache.aop;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;

import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.utils.LogUtils;

@Slf4j
public class SpelEvaluator {

    private final ExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();
    private final ConcurrentMap<String, String[]> paramNameCache = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, Expression> exprCache = new ConcurrentHashMap<>();

    public EvaluationContext buildContext(Method method, Object[] args, Object ret) {
        StandardEvaluationContext context = new StandardEvaluationContext();
        // 使用方法签名作为缓存键
        String cacheKey = generateCacheKey(method);
        String[] paramNames = paramNameCache.computeIfAbsent(cacheKey, key -> nameDiscoverer.getParameterNames(method));

        if (paramNames != null) {
            for (int i = 0; i < paramNames.length && i < args.length; i++) {
                context.setVariable(paramNames[i], args[i]);
            }
        }
        // 兼容 #p0 #a0
        for (int i = 0; i < args.length; i++) {
            context.setVariable("p" + i, args[i]);
            context.setVariable("a" + i, args[i]);
        }
        if (ret != null) {
            context.setVariable("result", ret);
        }
        return context;
    }
    public String evalString(EvaluationContext ctx, String expr, String def) {
        if (expr == null || expr.isEmpty()) return def;
        Object val = getExpression(expr).getValue(ctx);
        LogUtils.debug(log, "SpEL eval: '{}' => {}", expr, val);
        return val == null ? def : String.valueOf(val);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> evalMap(EvaluationContext ctx, String expr) {
        if (expr == null || expr.isEmpty()) return Collections.emptyMap();
        Object val = getExpression(expr).getValue(ctx);
        if (val instanceof Map) {
            return (Map<String, Object>) val;
        }
        LogUtils.debug(log, "SpEL eval: '{}' => {}", expr, val);
        return Collections.emptyMap();
    }
    public boolean evalBool(EvaluationContext ctx, String expr, boolean def) {
        if (expr == null || expr.isEmpty()) return def;
        Object val = getExpression(expr).getValue(ctx);
        LogUtils.debug(log, "SpEL eval: '{}' => {}", expr, val);
        return val instanceof Boolean ? (Boolean) val : def;
    }
    public Duration evalDuration(EvaluationContext ctx, String expr, Duration def) {
        if (expr == null || expr.isEmpty()) return def;
        Object val = getExpression(expr).getValue(ctx);
        if (val instanceof Duration) return (Duration) val;

        String str = String.valueOf(val).trim();
        if (str.isEmpty()) return def;

        // 尝试 ISO-8601 格式
        try {
            return Duration.parse(str);
        } catch (Exception ignored) {
        }

        // 尝试自定义格式：1h, 30m, 2d, 1.5s 等
        try {
            return parseDurationCustom(str);
        } catch (Exception ignored) {
        }

        LogUtils.debug(log, "SpEL eval: '{}' => {}", expr, val);
        return def;
    }
    public Long evalLong(EvaluationContext ctx, String expr, Long def) {
        if (expr == null || expr.isEmpty()) return def;
        Object val = getExpression(expr).getValue(ctx);
        if (val == null) return def;
        if (val instanceof Number) return ((Number) val).longValue();
        try {
            return Long.parseLong(val.toString());
        } catch (Exception ignored) {
        }

        LogUtils.debug(log, "SpEL eval: '{}' => {}", expr, val);
        return def;
    }
    public <T> T evalObject(EvaluationContext ctx, String expr, Class<T> type, T def) {
        if (expr == null || expr.isEmpty()) return def;
        try {
            Object val = getExpression(expr).getValue(ctx, type);
            LogUtils.debug(log, "SpEL eval: '{}' => {}", expr, val);
            return val != null ? (T) val : def;
        } catch (Exception e) {
            return def;
        }
    }
    private Duration parseDurationCustom(String input) {
        input = input.toLowerCase();
        if (input.matches("\\d+(\\.\\d+)?[smhdw]")) {
            char unit = input.charAt(input.length() - 1);
            double value = Double.parseDouble(input.substring(0, input.length() - 1));
            switch (unit) {
                case 'w':
                    return Duration.ofSeconds((long) (value * 7 * 24 * 3600));
                case 'd':
                    return Duration.ofDays((long) value);
                case 'h':
                    return Duration.ofHours((long) value);
                case 'm':
                    return Duration.ofMinutes((long) value);
                case 's':
                    return Duration.ofSeconds((long) value);
            }
        }
        throw new IllegalArgumentException("Unsupported duration format: " + input);
    }

    private String generateCacheKey(Method method) {
        return method.getDeclaringClass().getName()
                + "#" + method.getName()
                + "(" + Arrays.stream(method.getParameterTypes())
                .map(Class::getName)
                .collect(Collectors.joining(","))
                + ")";
    }

    private Expression getExpression(String expr) {
        return exprCache.computeIfAbsent(expr, parser::parseExpression);
    }

}

