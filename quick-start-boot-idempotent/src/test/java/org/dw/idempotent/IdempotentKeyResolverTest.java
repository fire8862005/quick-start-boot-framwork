package org.dw.idempotent;

import java.util.concurrent.atomic.AtomicReference;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import quick.start.boot.core.aop.MethodKeySupport;
import static org.assertj.core.api.Assertions.*;

class IdempotentKeyResolverTest {

    private final AtomicReference<String> observed = new AtomicReference<>();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, IdempotentAutoConfiguration.class))
        .withPropertyValues("quick.start.boot.idempotent.enabled=true")
        .withBean(IdempotentOperations.class, () -> new IdempotentOperations() {
            @Override
            public <T> T execute(IdempotentRequest request, IdempotentAction<T> action) throws Throwable {
                observed.set(request.key());
                return action.execute();
            }
        });

    @Test
    void typedResolverReadsCurrentContextAndArgumentsWithoutStartupInvocation() {
        var resolver = new CurrentKeyResolver();
        runner.withBean(CurrentKeyResolver.class, () -> resolver).withBean(TypedService.class).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(observed).hasValue(null);
            assertThat(resolver.calls).hasValue(0);
            try {
                resolver.user.set("user-1");
                assertThat(context.getBean(TypedService.class).call("order-1")).isEqualTo("ok");
                assertThat(observed).hasValue("user-1:order-1");
                resolver.user.set("user-2");
                context.getBean(TypedService.class).call("order-2");
                assertThat(observed).hasValue("user-2:order-2");
                resolver.user.remove();
                assertThatThrownBy(() -> context.getBean(TypedService.class).call("order-3"))
                    .isInstanceOf(IllegalArgumentException.class);
                assertThat(observed).hasValue("user-2:order-2");
            }
            finally {
                resolver.user.remove();
            }
        });
    }

    @Test
    void missingOrAmbiguousResolverFailsAtStartupEvenWithPrimaryCandidate() {
        runner.withBean(TypedService.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("found 0");
        });
        runner.withBean(TypedService.class)
            .withBean("first", CurrentKeyResolver.class, CurrentKeyResolver::new,
                    definition -> definition.setPrimary(true))
            .withBean("second", CurrentKeyResolver.class, CurrentKeyResolver::new)
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).hasMessageContaining("found 2");
            });
    }

    @Test
    void conflictingSelectorsFailAtStartup() {
        runner.withBean(ConflictService.class).withBean(CurrentKeyResolver.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("must not be configured together");
        });
    }

    @Test
    void missingSpelBeanAndInvalidSyntaxFailAtStartup() {
        runner.withBean(MissingBeanService.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("missing bean: absent");
        });
        runner.withBean(InvalidExpressionService.class).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void existingSpelBeanIsNotInvokedAtStartupAndKeepsWorking() {
        runner.withBean("identity", Identity.class).withBean(SpelService.class).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(observed).hasValue(null);
            assertThat(context.getBean(Identity.class).calls).hasValue(0);
            context.getBean(SpelService.class).call("request-1");
            assertThat(observed).hasValue("user:request-1");
            assertThat(context.getBean(Identity.class).calls).hasValue(1);
        });
    }

    @Test
    void spelKeysAcceptNumbersAndUuids() {
        runner.withBean(ValueService.class).run(context -> {
            assertThat(context).hasNotFailed();
            context.getBean(ValueService.class).call(42);
            assertThat(observed).hasValue("42");
            UUID id = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");
            context.getBean(ValueService.class).call(id);
            assertThat(observed).hasValue(id.toString());
        });
    }

    @Test
    void resolverTypeValidationDoesNotInitializeLazyFactoryBeans() {
        LazyResolverFactory.instances.set(0);
        var beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerBeanDefinition("resolverFactory",
                BeanDefinitionBuilder.genericBeanDefinition(LazyResolverFactory.class)
                    .setLazyInit(true)
                    .getBeanDefinition());

        assertThatNoException().isThrownBy(() -> MethodKeySupport.validate("", CurrentKeyResolver.class,
                IdempotentKeyResolver.class, beanFactory, true, "Idempotent requires key or keyResolver"));
        assertThat(LazyResolverFactory.instances).hasValue(0);
    }

    @Test
    void lazyBusinessBeanIsValidatedWithoutInstantiation() {
        runner.withBean("lazy", MissingBeanService.class, () -> {
            throw new AssertionError("Must not instantiate lazy bean");
        }, definition -> definition.setLazyInit(true)).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("missing bean: absent");
        });
    }

    @Test
    void disabledAnnotationsDoNotRequireResolverBeans() {
        runner.withPropertyValues("quick.start.boot.idempotent.annotation-enabled=false")
            .withBean(TypedService.class)
            .run(context -> assertThat(context).hasNotFailed());
    }

    public static class CurrentKeyResolver implements IdempotentKeyResolver {

        final ThreadLocal<String> user = new ThreadLocal<>();

        final java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();

        @Override
        public String resolve(KeyResolutionContext context) {
            calls.incrementAndGet();
            if (user.get() == null) {
                return null;
            }
            assertThat(context.target()).isInstanceOf(TypedService.class);
            assertThat(context.method().getName()).isEqualTo("call");
            Object[] copy = context.arguments();
            copy[0] = "changed";
            return user.get() + ":" + context.arguments()[0];
        }

    }

    static class TypedService {

        @Idempotent(resource = "orders", keyResolver = CurrentKeyResolver.class)
        public String call(String orderId) {
            return "ok";
        }

    }

    static class ConflictService {

        @Idempotent(resource = "orders", key = "#p0", keyResolver = CurrentKeyResolver.class)
        public void call(String orderId) {
        }

    }

    static class MissingBeanService {

        @Idempotent(resource = "orders", key = "@absent.userId()")
        public void call() {
        }

    }

    static class InvalidExpressionService {

        @Idempotent(resource = "orders", key = "#p0[")
        public void call() {
        }

    }

    public static class Identity {

        final java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();

        public String userId() {
            calls.incrementAndGet();
            return "user";
        }

    }

    static class SpelService {

        @Idempotent(resource = "orders", key = "@identity.userId() + ':' + #p0")
        public void call(String requestId) {
        }

    }

    static class ValueService {

        @Idempotent(resource = "orders", key = "#p0")
        public void call(Object value) {
        }

    }

    static class LazyResolverFactory implements FactoryBean<CurrentKeyResolver> {

        static final java.util.concurrent.atomic.AtomicInteger instances = new java.util.concurrent.atomic.AtomicInteger();

        LazyResolverFactory() {
            instances.incrementAndGet();
        }

        @Override
        public CurrentKeyResolver getObject() {
            return new CurrentKeyResolver();
        }

        @Override
        public Class<?> getObjectType() {
            return CurrentKeyResolver.class;
        }

    }

    @Test
    void resolverCanBeAnInterfaceExposedByAJdkProxy() {
        var proxyFactory = new org.springframework.aop.framework.ProxyFactory(new InterfaceResolverImpl());
        proxyFactory.setInterfaces(UserResolver.class);
        runner.withBean(UserResolver.class, () -> (UserResolver) proxyFactory.getProxy())
            .withBean(InterfaceResolverService.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                context.getBean(InterfaceResolverService.class).call();
                assertThat(observed).hasValue("proxy-user");
            });
    }

    public interface UserResolver extends IdempotentKeyResolver {

    }

    public static class InterfaceResolverImpl implements UserResolver {

        @Override
        public String resolve(KeyResolutionContext context) {
            return "proxy-user";
        }

    }

    static class InterfaceResolverService {

        @Idempotent(resource = "orders", keyResolver = UserResolver.class)
        public void call() {
        }

    }

    @Test
    void scopedProxyIsOneCandidateAndTargetIsNotCreatedAtStartup() {
        ScopedResolver.instances.set(0);
        runner
            .withInitializer(context -> context.getBeanFactory()
                .registerScope("request", new org.springframework.context.support.SimpleThreadScope()))
            .withUserConfiguration(ScopedConfiguration.class)
            .withBean(ScopedService.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(ScopedResolver.instances).hasValue(0);
                context.getBean(ScopedService.class).call();
                assertThat(observed).hasValue("scoped-user");
                assertThat(ScopedResolver.instances).hasValue(1);
            });
    }

    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    static class ScopedConfiguration {

        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Scope(value = "request",
                proxyMode = org.springframework.context.annotation.ScopedProxyMode.TARGET_CLASS)
        ScopedResolver scopedResolver() {
            return new ScopedResolver();
        }

    }

    public static class ScopedResolver implements IdempotentKeyResolver {

        static final java.util.concurrent.atomic.AtomicInteger instances = new java.util.concurrent.atomic.AtomicInteger();

        public ScopedResolver() {
            instances.incrementAndGet();
        }

        @Override
        public String resolve(KeyResolutionContext context) {
            return "scoped-user";
        }

    }

    static class ScopedService {

        @Idempotent(resource = "orders", keyResolver = ScopedResolver.class)
        public void call() {
        }

    }

    @Test
    void missingKeySelectorFailsAtStartup() {
        runner.withBean(NoSelectorService.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("requires key or keyResolver");
        });
    }

    static class NoSelectorService {

        @Idempotent(resource = "orders")
        public void call() {
        }

    }

}
