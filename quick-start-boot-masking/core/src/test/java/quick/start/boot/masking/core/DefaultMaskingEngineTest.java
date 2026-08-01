package quick.start.boot.masking.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import quick.start.boot.masking.api.MaskingContext;
import quick.start.boot.masking.api.MaskingPolicy;
import quick.start.boot.masking.api.MaskingRequest;
import quick.start.boot.masking.api.MaskingStrategy;
import quick.start.boot.masking.api.exception.MaskingConfigurationException;
import quick.start.boot.masking.api.exception.MaskingExecutionException;

class DefaultMaskingEngineTest {

    @Test
    void shouldMaskWithRegisteredComponents() {
        DefaultMaskingEngine engine = new DefaultMaskingEngine(List.of(new TestStrategy()), List.of(new TestPolicy()));
        String result = engine.mask(request("secret", TestStrategy.class, TestPolicy.class));
        assertThat(result).isEqualTo("masked");
    }

    @Test
    void shouldReturnOriginalValueWhenPolicyDeclines() {
        AtomicBoolean invoked = new AtomicBoolean();
        MaskingStrategy strategy = new TrackingStrategy(invoked);
        DefaultMaskingEngine engine = new DefaultMaskingEngine(List.of(strategy), List.of(new DeclinePolicy()));
        assertThat(engine.mask(request("secret", TrackingStrategy.class, DeclinePolicy.class))).isEqualTo("secret");
        assertThat(invoked).isFalse();
    }

    @Test
    void shouldReturnNullWithoutInvokingComponents() {
        DefaultMaskingEngine engine = new DefaultMaskingEngine(List.of(), List.of());
        assertThat(engine.mask(request(null, TestStrategy.class, TestPolicy.class))).isNull();
    }

    @Test
    void shouldRejectMissingAndDuplicateComponents() {
        DefaultMaskingEngine engine = new DefaultMaskingEngine(List.of(), List.of());
        assertThatThrownBy(() -> engine.mask(request("secret", TestStrategy.class, TestPolicy.class)))
            .isInstanceOf(MaskingConfigurationException.class)
            .hasMessageNotContaining("secret");
        assertThatThrownBy(() -> new DefaultMaskingEngine(List.of(new TestStrategy(), new TestStrategy()), List.of()))
            .isInstanceOf(MaskingConfigurationException.class);
        assertThatThrownBy(() -> new DefaultMaskingEngine(List.of(), List.of(new TestPolicy(), new TestPolicy())))
            .isInstanceOf(MaskingConfigurationException.class);
    }

    @Test
    void shouldWrapExecutionFailureWithoutLeakingValue() {
        DefaultMaskingEngine engine = new DefaultMaskingEngine(List.of(new FailingStrategy()),
                List.of(new TestPolicy()));
        assertThatThrownBy(() -> engine.mask(request("secret", FailingStrategy.class, TestPolicy.class)))
            .isInstanceOf(MaskingExecutionException.class)
            .hasMessageNotContaining("secret");
    }

    @Test
    void shouldWrapPolicyFailureWithoutLeakingValue() {
        DefaultMaskingEngine engine = new DefaultMaskingEngine(List.of(new TestStrategy()),
                List.of(new FailingPolicy()));
        assertThatThrownBy(() -> engine.mask(request("secret", TestStrategy.class, FailingPolicy.class)))
            .isInstanceOf(MaskingExecutionException.class)
            .hasMessageNotContaining("secret");
    }

    @Test
    void shouldRejectNullComponentTypesWithModuleException() {
        DefaultMaskingEngine engine = new DefaultMaskingEngine(List.of(new TestStrategy()), List.of(new TestPolicy()));
        assertThatThrownBy(() -> engine.mask(request("secret", null, TestPolicy.class)))
            .isInstanceOf(MaskingConfigurationException.class)
            .hasMessageNotContaining("secret");
        assertThatThrownBy(() -> engine.mask(request("secret", TestStrategy.class, null)))
            .isInstanceOf(MaskingConfigurationException.class)
            .hasMessageNotContaining("secret");
    }

    private MaskingRequest request(String value, Class<? extends MaskingStrategy> strategy,
            Class<? extends MaskingPolicy> policy) {
        return new MaskingRequest(new MaskingContext(this, "value", value, strategy), policy);
    }

    static class TestStrategy implements MaskingStrategy {

        public String mask(String value) {
            return "masked";
        }

    }

    static class TrackingStrategy implements MaskingStrategy {

        private final AtomicBoolean invoked;

        TrackingStrategy(AtomicBoolean invoked) {
            this.invoked = invoked;
        }

        public String mask(String value) {
            invoked.set(true);
            return "masked";
        }

    }

    static class FailingStrategy implements MaskingStrategy {

        public String mask(String value) {
            throw new IllegalStateException();
        }

    }

    static class TestPolicy implements MaskingPolicy {

        public boolean shouldMask(MaskingContext context) {
            return true;
        }

    }

    static class DeclinePolicy implements MaskingPolicy {

        public boolean shouldMask(MaskingContext context) {
            return false;
        }

    }

    static class FailingPolicy implements MaskingPolicy {

        public boolean shouldMask(MaskingContext context) {
            throw new IllegalStateException();
        }

    }

}
