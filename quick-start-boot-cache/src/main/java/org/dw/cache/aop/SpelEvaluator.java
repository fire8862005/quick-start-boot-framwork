package org.dw.cache.aop;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.Collections;
import java.util.Map;

import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

public class SpelEvaluator {

    private final ExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();

    public EvaluationContext buildContext(Method method, Object[] args, Object ret) {
        StandardEvaluationContext context = new StandardEvaluationContext();
        String[] paramNames = nameDiscoverer.getParameterNames(method);
        if (paramNames != null) {
            for (int i = 0; i < paramNames.length; i++) {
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
        Object val = parser.parseExpression(expr).getValue(ctx);
        return val == null ? def : String.valueOf(val);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> evalMap(EvaluationContext ctx, String expr) {
        if (expr == null || expr.isEmpty()) return Collections.emptyMap();
        Object val = parser.parseExpression(expr).getValue(ctx);
        if (val instanceof Map) {
            return (Map<String, Object>) val;
        }
        return Collections.emptyMap();
    }

    public boolean evalBool(EvaluationContext ctx, String expr, boolean def) {
        if (expr == null || expr.isEmpty()) return def;
        Object val = parser.parseExpression(expr).getValue(ctx);
        return val instanceof Boolean ? (Boolean) val : def;
    }

    public Duration evalDuration(EvaluationContext ctx, String expr, Duration def) {
        if (expr == null || expr.isEmpty()) return def;
        Object val = parser.parseExpression(expr).getValue(ctx);
        if (val instanceof Duration) return (Duration) val;
        try {
            return Duration.parse(String.valueOf(val));
        } catch (Exception ignored) {
        }
        return def;
    }
}

