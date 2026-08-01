package quick.start.boot.masking.jackson;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import quick.start.boot.masking.api.MaskingContext;
import quick.start.boot.masking.api.MaskingPolicy;
import quick.start.boot.masking.api.MaskingStrategy;
import quick.start.boot.masking.api.exception.MaskingConfigurationException;
import quick.start.boot.masking.core.DefaultMaskingEngine;
import quick.start.boot.masking.core.builtin.AlwaysMaskingPolicy;
import quick.start.boot.masking.core.builtin.EmailMaskingStrategy;
import quick.start.boot.masking.core.builtin.MobilePhoneMaskingStrategy;
import quick.start.boot.masking.core.builtin.NullMaskingStrategy;
import quick.start.boot.masking.jackson.annotation.Mask;

class MaskingJacksonModuleTest {

    @Test
    void shouldKeepFieldConfigurationsIsolated() throws Exception {
        ObjectMapper mapper = mapper(List.of(new MobilePhoneMaskingStrategy(), new EmailMaskingStrategy()),
                List.of(new AlwaysMaskingPolicy()));
        String json = mapper.writeValueAsString(new Contact("13512345678", "demo@example.com"));
        assertThat(json).contains("135****5678").contains("d***@example.com");
    }

    @Test
    void shouldRemainStableDuringConcurrentSerialization() throws Exception {
        ObjectMapper mapper = mapper(List.of(new MobilePhoneMaskingStrategy(), new EmailMaskingStrategy()),
                List.of(new AlwaysMaskingPolicy()));
        Callable<String> task = () -> mapper.writeValueAsString(new Contact("13512345678", "demo@example.com"));
        var executor = Executors.newFixedThreadPool(8);
        try {
            var futures = executor.invokeAll(IntStream.range(0, 100).mapToObj(index -> task).toList());
            for (var future : futures) {
                assertThat(future.get()).contains("135****5678").contains("d***@example.com");
            }
        }
        finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldSupportGetterAndRecordComponentAnnotations() throws Exception {
        ObjectMapper mapper = mapper(List.of(new MobilePhoneMaskingStrategy()), List.of(new AlwaysMaskingPolicy()));
        assertThat(mapper.writeValueAsString(new GetterPayload("13512345678"))).contains("135****5678");
        assertThat(mapper.writeValueAsString(new RecordPayload("13512345678"))).contains("135****5678");
    }

    @Test
    void shouldExposeContextToCustomPolicy() throws Exception {
        ContextPolicy.lastContext = null;
        ObjectMapper mapper = mapper(List.of(new PrefixStrategy()), List.of(new ContextPolicy()));
        OwnerPayload payload = new OwnerPayload("secret");
        assertThat(mapper.writeValueAsString(payload)).contains("masked");
        assertThat(ContextPolicy.lastContext.owner()).isSameAs(payload);
        assertThat(ContextPolicy.lastContext.propertyName()).isEqualTo("value");
        assertThat(ContextPolicy.lastContext.value()).isEqualTo("secret");
    }

    @Test
    void shouldWriteNullForNullInputAndNullResult() throws Exception {
        ObjectMapper mapper = mapper(List.of(new NullMaskingStrategy()), List.of(new AlwaysMaskingPolicy()));
        assertThat(mapper.writeValueAsString(new NullPayload(null))).isEqualTo("{\"value\":null}");
        assertThat(mapper.writeValueAsString(new NullPayload("secret"))).isEqualTo("{\"value\":null}");
    }

    @Test
    void shouldRejectNonStringProperty() {
        ObjectMapper mapper = mapper(List.of(new PrefixStrategy()), List.of(new AlwaysMaskingPolicy()));
        assertThatThrownBy(() -> mapper.writeValueAsString(new InvalidPayload(1)))
            .isInstanceOf(MaskingConfigurationException.class);
    }

    @Test
    void shouldFailWithoutWritingOriginalValueWhenComponentIsMissing() {
        ObjectMapper mapper = mapper(List.of(), List.of(new AlwaysMaskingPolicy()));
        assertThatThrownBy(() -> mapper.writeValueAsString(new MissingPayload("secret")))
            .hasMessageNotContaining("secret");
    }

    @Test
    void shouldFailWithoutWritingOriginalValueWhenStrategyThrows() {
        ObjectMapper mapper = mapper(List.of(new FailingStrategy()), List.of(new AlwaysMaskingPolicy()));
        assertThatThrownBy(() -> mapper.writeValueAsString(new FailingPayload("secret")))
            .hasMessageNotContaining("secret");
    }

    private ObjectMapper mapper(List<? extends MaskingStrategy> strategies, List<? extends MaskingPolicy> policies) {
        return new ObjectMapper()
            .registerModule(new MaskingJacksonModule(new DefaultMaskingEngine(strategies, policies)));
    }

    record Contact(@Mask(strategy = MobilePhoneMaskingStrategy.class) String mobile,
            @Mask(strategy = EmailMaskingStrategy.class) String email) {
    }

    record RecordPayload(@Mask(strategy = MobilePhoneMaskingStrategy.class) String mobile) {
    }

    record OwnerPayload(@Mask(strategy = PrefixStrategy.class, policy = ContextPolicy.class) String value) {
    }

    record NullPayload(@Mask(strategy = NullMaskingStrategy.class) String value) {
    }

    record InvalidPayload(@Mask(strategy = PrefixStrategy.class) Integer value) {
    }

    record MissingPayload(@Mask(strategy = PrefixStrategy.class) String value) {
    }

    record FailingPayload(@Mask(strategy = FailingStrategy.class) String value) {
    }

    static final class GetterPayload {

        private final String mobile;

        GetterPayload(String mobile) {
            this.mobile = mobile;
        }

        @Mask(strategy = MobilePhoneMaskingStrategy.class)
        public String getMobile() {
            return mobile;
        }

    }

    static final class PrefixStrategy implements MaskingStrategy {

        @Override
        public String mask(String value) {
            return "masked";
        }

    }

    static final class ContextPolicy implements MaskingPolicy {

        private static volatile MaskingContext lastContext;

        @Override
        public boolean shouldMask(MaskingContext context) {
            lastContext = context;
            return true;
        }

    }

    static final class FailingStrategy implements MaskingStrategy {

        @Override
        public String mask(String value) {
            throw new IllegalStateException("内部失败");
        }

    }

}
