package org.dw.idempotent;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.context.expression.BeanFactoryResolver;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.util.Assert;

final class MethodRuleSupport {

    private static final SpelExpressionParser PARSER = new SpelExpressionParser();

    private static final DefaultParameterNameDiscoverer PARAMETERS = new DefaultParameterNameDiscoverer();

    private MethodRuleSupport() {
    }

    static String key(ProceedingJoinPoint point, String expression, BeanFactory beanFactory) {
        var method = AopUtils.getMostSpecificMethod(((MethodSignature) point.getSignature()).getMethod(),
                point.getTarget().getClass());
        var context = new MethodBasedEvaluationContext(point.getTarget(), method, point.getArgs(), PARAMETERS);
        context.setBeanResolver(new BeanFactoryResolver(beanFactory));
        Object value = PARSER.parseExpression(expression).getValue(context);
        Assert.notNull(value, "Key expression must not return null");
        Assert.isTrue(value instanceof CharSequence || value instanceof Number || value instanceof java.util.UUID,
                "Key expression must return a string, number or UUID");
        String key = value.toString();
        Assert.hasText(key, "Key expression must not return blank");
        return key;
    }

    static String digest(String resource, String key) {
        try {
            // 长度前缀消除拼接歧义，摘要避免业务标识直接暴露在 Redis 键中。
            byte[] bytes = (resource.length() + ":" + resource + key).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        }
        catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

}
