package quick.start.boot.core.aop;

import java.lang.reflect.Method;
import java.lang.annotation.Annotation;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.BeanFactoryUtils;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.context.expression.BeanFactoryResolver;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.expression.spel.SpelNode;
import org.springframework.expression.spel.ast.BeanReference;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.aop.scope.ScopedProxyUtils;
import org.springframework.util.Assert;

public final class MethodKeySupport {

    private static final SpelExpressionParser PARSER = new SpelExpressionParser();

    private static final DefaultParameterNameDiscoverer PARAMETERS = new DefaultParameterNameDiscoverer();

    private MethodKeySupport() {
    }

    public static <A extends Annotation> A annotation(Method method, Class<?> targetClass, Class<A> annotationType) {
        return AnnotatedElementUtils.findMergedAnnotation(AopUtils.getMostSpecificMethod(method, targetClass),
                annotationType);
    }

    public static String resolve(MethodInvocation invocation, String expression, boolean resolverSelected,
            Supplier<String> resolver, boolean required, String requiredMessage, BeanFactory beanFactory) {
        Assert.isTrue(expression.isBlank() || !resolverSelected, "key and keyResolver must not be configured together");
        if (resolverSelected) {
            String key = resolver.get();
            Assert.hasText(key, "Key resolver must not return null or blank");
            return key;
        }
        if (expression.isBlank() && !required) {
            return "";
        }
        Assert.hasText(expression, requiredMessage);
        return key(invocation, expression, beanFactory);
    }

    public static <R, C> String resolveBean(MethodInvocation invocation, Class<? extends R> resolverType,
            BeanFactory beanFactory, KeyContextFactory<C> contextFactory, BiFunction<R, C, String> resolver) {
        Method method = AopUtils.getMostSpecificMethod(invocation.getMethod(), invocation.getThis().getClass());
        C context = contextFactory.create(invocation.getThis(), method, invocation.getArguments());
        return resolver.apply(beanFactory.getBean(resolverType), context);
    }

    public static void validate(String expression, Class<?> resolverType, Class<?> resolverMarker,
            ListableBeanFactory beanFactory, boolean required, String requiredMessage) {
        boolean resolverSelected = resolverType != resolverMarker;
        Assert.isTrue(expression.isBlank() || !resolverSelected, "key and keyResolver must not be configured together");
        if (resolverSelected) {
            validateResolver(resolverType, beanFactory);
            return;
        }
        if (required) {
            Assert.hasText(expression, requiredMessage);
        }
        if (!expression.isBlank()) {
            validateReferences(PARSER.parseRaw(expression).getAST(), beanFactory);
        }
    }

    private static void validateResolver(Class<?> resolverType, ListableBeanFactory beanFactory) {
        String[] names = java.util.Arrays
            .stream(BeanFactoryUtils.beanNamesForTypeIncludingAncestors(beanFactory, resolverType, true, false))
            .filter(name -> !ScopedProxyUtils.isScopedTarget(name))
            .toArray(String[]::new);
        Assert.isTrue(names.length == 1,
                "Expected exactly one key resolver bean of type " + resolverType.getName() + ", found " + names.length);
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

    public static String key(MethodInvocation invocation, String expression, BeanFactory beanFactory) {
        Method method = AopUtils.getMostSpecificMethod(invocation.getMethod(), invocation.getThis().getClass());
        var context = new MethodBasedEvaluationContext(invocation.getThis(), method, invocation.getArguments(),
                PARAMETERS);
        context.setBeanResolver(new BeanFactoryResolver(beanFactory));
        Object value = PARSER.parseExpression(expression).getValue(context);
        Assert.notNull(value, "Key expression must not return null");
        Assert.isTrue(value instanceof CharSequence || value instanceof Number || value instanceof java.util.UUID,
                "Key expression must return a string, number or UUID");
        String key = value.toString();
        Assert.hasText(key, "Key expression must not return blank");
        return key;
    }

    public static String digest(String resource, String key) {
        try {
            byte[] bytes = (resource.length() + ":" + resource + key).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        }
        catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @FunctionalInterface
    public interface KeyContextFactory<C> {

        C create(Object target, Method method, Object[] arguments);

    }

}
