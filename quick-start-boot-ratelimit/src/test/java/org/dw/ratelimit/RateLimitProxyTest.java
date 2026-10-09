package org.dw.ratelimit;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.assertj.core.api.Assertions.*;

class RateLimitProxyTest {

    private final AtomicInteger calls = new AtomicInteger();

    private final AtomicReference<String> resource = new AtomicReference<>();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, RateLimitAutoConfiguration.class))
        .withPropertyValues("quick.start.boot.ratelimit.enabled=true")
        .withBean(RateLimitOperations.class, () -> request -> {
            calls.incrementAndGet();
            resource.set(request.resource());
            return new RateLimitResult(true, 1, java.time.Duration.ofSeconds(1));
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

        @RateLimit(resource = "interface", key = "#p0")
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

        @RateLimit(resource = "generic", key = "#p0")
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

        @RateLimit(resource = "implementation", key = "#p0")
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

        @RateLimit(resource = "final", key = "#p0")
        public final String call(String id) {
            return "ok";
        }

    }

    static class PrivateMethodService {

        @RateLimit(resource = "private", key = "'one'")
        private void call() {
        }

    }

    static class StaticMethodService {

        @RateLimit(resource = "static", key = "'one'")
        public static void call() {
        }

    }

    static class UnexposedImplementation implements Contract {

        public String call(String id) {
            return "ok";
        }

        @RateLimit(resource = "hidden", key = "'one'")
        public void hidden() {
        }

    }

}
