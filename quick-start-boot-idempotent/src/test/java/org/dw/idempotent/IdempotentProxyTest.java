package org.dw.idempotent;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.autoproxy.AutoProxyUtils;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.beans.factory.FactoryBean;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.env.StandardEnvironment;
import static org.assertj.core.api.Assertions.*;

class IdempotentProxyTest {

    private final AtomicInteger calls = new AtomicInteger();

    private final AtomicReference<String> resource = new AtomicReference<>();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, IdempotentAutoConfiguration.class))
        .withPropertyValues("quick.start.boot.idempotent.enabled=true")
        .withBean(IdempotentOperations.class, () -> new IdempotentOperations() {
            @Override
            public <T> T execute(IdempotentRequest request, IdempotentAction<T> action) throws Throwable {
                calls.incrementAndGet();
                resource.set(request.resource());
                return action.execute();
            }
        });

    @Test
    void interfaceAnnotationWorksWithJdkAndCglibProxies() {
        for (boolean cglib : new boolean[] { false, true }) {
            runner.withPropertyValues("spring.aop.proxy-target-class=" + cglib)
                .withBean(Implementation.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    calls.set(0);
                    assertThat(context.getBean(Contract.class).call("one")).isEqualTo("ok");
                    assertThat(calls).hasValue(1);
                    assertThat(resource).hasValue("interface");
                });
        }
    }

    @Test
    void implementationAnnotationOverridesInterfaceForBothProxyTypes() {
        for (boolean cglib : new boolean[] { false, true }) {
            runner.withPropertyValues("spring.aop.proxy-target-class=" + cglib)
                .withBean(OverrideImplementation.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    calls.set(0);
                    context.getBean(Contract.class).call("one");
                    assertThat(calls).hasValue(1);
                    assertThat(resource).hasValue("implementation");
                });
        }
    }

    @Test
    void finalMethodFailsForCglibButWorksThroughJdkInterface() {
        runner.withBean(FinalImplementation.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("cannot intercept final");
        });
        runner.withPropertyValues("spring.aop.proxy-target-class=false")
            .withBean(FinalImplementation.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                context.getBean(Contract.class).call("one");
                assertThat(calls).hasValue(1);
            });
        runner.withBean(FinalMethodService.class).run(context -> assertThat(context).hasFailed());
        runner
            .withBean("lazy", FinalMethodService.class, FinalMethodService::new,
                    definition -> definition.setLazyInit(true))
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).hasMessageContaining("cannot intercept final");
            });
    }

    @Test
    void privateAndStaticDeclarationsFailAtStartup() {
        runner.withBean(PrivateMethodService.class).run(context -> assertThat(context).hasFailed());
        runner.withBean(StaticMethodService.class).run(context -> assertThat(context).hasFailed());
    }

    @Test
    void annotatedImplementationMethodNotExposedByJdkProxyFailsAtStartup() {
        runner.withPropertyValues("spring.aop.proxy-target-class=false")
            .withBean(UnexposedImplementation.class)
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).hasMessageContaining("must be exposed");
            });
    }

    public interface Contract {

        @Idempotent(resource = "interface", key = "#p0")
        String call(String id);

    }

    @Test
    void disabledSpringAopFailsInsteadOfSilentlyBypassingProtection() {
        runner.withPropertyValues("spring.aop.auto=false").withBean(Implementation.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasMessageContaining("requires an active Spring AOP proxy");
        });
    }

    @Test
    void lazyBeanProxyTypeIsValidatedFromBeanDefinitionMetadata() {
        runner.withPropertyValues("spring.aop.proxy-target-class=false")
            .withBean("unexposed", UnexposedImplementation.class, UnexposedImplementation::new,
                    definition -> definition.setLazyInit(true))
            .run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).hasMessageContaining("must be exposed");
            });

        runner.withPropertyValues("spring.aop.proxy-target-class=false")
            .withBean("unexposed", UnexposedImplementation.class, UnexposedImplementation::new, definition -> {
                definition.setLazyInit(true);
                definition.setAttribute(AutoProxyUtils.PRESERVE_TARGET_CLASS_ATTRIBUTE, true);
            })
            .run(context -> {
                assertThat(context).hasNotFailed();
                context.getBean("unexposed", UnexposedImplementation.class).hidden();
                assertThat(calls).hasValue(1);
            });
    }

    @Test
    void validatorDoesNotInitializeFactoryBeansToDiscoverTypes() {
        LazyProductFactory.instances.set(0);
        var beanFactory = new DefaultListableBeanFactory();
        beanFactory.registerBeanDefinition("lazyProduct",
                BeanDefinitionBuilder.genericBeanDefinition(LazyProductFactory.class)
                    .setLazyInit(true)
                    .getBeanDefinition());

        new IdempotentAnnotationValidator(beanFactory, new StandardEnvironment()).afterSingletonsInstantiated();

        assertThat(LazyProductFactory.instances).hasValue(0);
    }

    @Test
    void lazyClassWithoutInterfacesUsesCglibProxy() {
        runner.withPropertyValues("spring.aop.proxy-target-class=false")
            .withBean("lazyClass", LazyClassService.class, LazyClassService::new,
                    definition -> definition.setLazyInit(true))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(LazyClassService.class).call()).isEqualTo("ok");
                assertThat(calls).hasValue(1);
            });
    }

    @Test
    void genericInterfaceAnnotationsWorkWithBothProxyTypes() {
        for (boolean cglib : new boolean[] { false, true }) {
            runner.withPropertyValues("spring.aop.proxy-target-class=" + cglib)
                .withBean(GenericImplementation.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    calls.set(0);
                    @SuppressWarnings("unchecked")
                    GenericContract<String> service = context.getBean(GenericContract.class);
                    assertThat(service.call("one")).isEqualTo("one");
                    assertThat(calls).hasValue(1);
                });
        }
    }

    public interface GenericContract<T> {

        @Idempotent(resource = "generic", key = "#p0")
        T call(T id);

    }

    static class GenericImplementation implements GenericContract<String> {

        public String call(String id) {
            return id;
        }

    }

    static class Implementation implements Contract {

        public String call(String id) {
            return "ok";
        }

    }

    static class OverrideImplementation implements Contract {

        @Idempotent(resource = "implementation", key = "#p0")
        public String call(String id) {
            return "ok";
        }

    }

    static class FinalImplementation implements Contract {

        public final String call(String id) {
            return "ok";
        }

    }

    static class FinalMethodService {

        @Idempotent(resource = "final", key = "#p0")
        public final String call(String id) {
            return "ok";
        }

    }

    static class PrivateMethodService {

        @Idempotent(resource = "private", key = "'one'")
        private void call() {
        }

    }

    static class StaticMethodService {

        @Idempotent(resource = "static", key = "'one'")
        public static void call() {
        }

    }

    static class UnexposedImplementation implements Contract {

        public String call(String id) {
            return "ok";
        }

        @Idempotent(resource = "hidden", key = "'one'")
        public void hidden() {
        }

    }

    @SuppressWarnings("rawtypes")
    static class LazyProductFactory implements FactoryBean {

        static final AtomicInteger instances = new AtomicInteger();

        LazyProductFactory() {
            instances.incrementAndGet();
        }

        @Override
        public Object getObject() {
            return new FactoryProduct();
        }

        @Override
        public Class<?> getObjectType() {
            return FactoryProduct.class;
        }

    }

    static class FactoryProduct {

        @Idempotent(resource = "factory", key = "'one'")
        public void call() {
        }

    }

    static class LazyClassService {

        @Idempotent(resource = "lazy", key = "'one'")
        public String call() {
            return "ok";
        }

    }

}
