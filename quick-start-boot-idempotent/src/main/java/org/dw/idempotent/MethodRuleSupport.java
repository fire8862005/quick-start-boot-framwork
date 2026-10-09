package org.dw.idempotent;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.aopalliance.intercept.MethodInvocation;
import java.lang.reflect.Method;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryUtils;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.aop.scope.ScopedProxyUtils;
import org.springframework.expression.spel.SpelNode;
import org.springframework.expression.spel.ast.BeanReference;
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

    static Idempotent annotation(Method method, Class<?> targetClass) {
        return AnnotatedElementUtils.findMergedAnnotation(AopUtils.getMostSpecificMethod(method, targetClass),
                Idempotent.class);
    }

    static String resolve(MethodInvocation point, String expression,
            Class<? extends IdempotentKeyResolver> resolverType, BeanFactory beanFactory) {
        Assert.isTrue(expression.isBlank() || resolverType == IdempotentKeyResolver.class,
                "key and keyResolver must not be configured together");
        if (resolverType != IdempotentKeyResolver.class) {
            var method = AopUtils.getMostSpecificMethod(point.getMethod(), point.getThis().getClass());
            String key = beanFactory.getBean(resolverType)
                .resolve(new KeyResolutionContext(point.getThis(), method, point.getArguments()));
            Assert.hasText(key, "Key resolver must not return null or blank");
            return key;
        }
        Assert.hasText(expression, "Idempotent requires key or keyResolver");
        return key(point, expression, beanFactory);
    }

    static void validate(String expression, Class<? extends IdempotentKeyResolver> resolverType,
            ListableBeanFactory beanFactory) {
        Assert.isTrue(expression.isBlank() || resolverType == IdempotentKeyResolver.class,
                "key and keyResolver must not be configured together");
        if (resolverType != IdempotentKeyResolver.class) {
            String[] names = java.util.Arrays
                .stream(BeanFactoryUtils.beanNamesForTypeIncludingAncestors(beanFactory, resolverType, true, false))
                .filter(name -> !ScopedProxyUtils.isScopedTarget(name))
                .toArray(String[]::new);
            Assert.isTrue(names.length == 1, "Expected exactly one key resolver bean of type " + resolverType.getName()
                    + ", found " + names.length);
        }
        else {
            Assert.hasText(expression, "Idempotent requires key or keyResolver");
            if (!expression.isBlank()) {
                validateReferences(PARSER.parseRaw(expression).getAST(), beanFactory);
            }
        }
    }

    private static void validateReferences(SpelNode node, BeanFactory beanFactory) {
        if (node instanceof BeanReference reference) {
            Assert.isTrue(beanFactory.containsBean(reference.getName()),
                    "Key expression references missing bean: " + reference.getName());
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            validateReferences(node.getChild(i), beanFactory);
        }
    }

    static String key(MethodInvocation point, String expression, BeanFactory beanFactory) {
        var method = AopUtils.getMostSpecificMethod(point.getMethod(), point.getThis().getClass());
        var context = new MethodBasedEvaluationContext(point.getThis(), method, point.getArguments(), PARAMETERS);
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
