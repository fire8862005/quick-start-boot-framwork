package org.dw.reliablemessage.autoconfigure;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Set;

import org.dw.reliablemessage.api.exception.ReliableMessageConfigurationException;
import org.dw.reliablemessage.api.port.ConsumerBlockStore;
import org.dw.reliablemessage.api.port.ConsumerClaimStore;
import org.dw.reliablemessage.api.port.ConsumerCommitLedger;
import org.dw.reliablemessage.api.port.ConsumerIdempotencyStore;
import org.dw.reliablemessage.api.port.ConsumerOffsetStore;
import org.dw.reliablemessage.api.port.ConsumerParkedStore;
import org.dw.reliablemessage.api.port.ConsumerRetryHandoff;
import org.dw.reliablemessage.api.port.ConsumerRetryStore;
import org.dw.reliablemessage.api.port.ConsumerStorageAdapter;
import org.dw.reliablemessage.api.port.ConsumerStorageCapability;
import org.dw.reliablemessage.api.port.ConsumerWorkStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 消费存储能力组合校验测试。
 */
class ConsumerStorageCapabilityValidatorTest {

    @Test
    void shouldAcceptCompleteProvider() {
        AllStoragePorts bean = mock(AllStoragePorts.class);
        stubMetadata(bean, "mongo", Set.of(ConsumerStorageCapability.values()));

        assertThatCode(() -> validator(bean).validate()).doesNotThrowAnyException();
    }

    @Test
    void shouldRejectMissingCapability() {
        AllStoragePorts bean = mock(AllStoragePorts.class);
        stubMetadata(bean, "mongo", Set.of(ConsumerStorageCapability.values()));

        // 通过缺失 port provider 模拟 Spring 中该能力没有候选 Bean。
        ConsumerStorageCapabilityValidator missing = new ConsumerStorageCapabilityValidator(available(bean),
                available(bean), available(bean), available(bean), available(bean), unavailable(), available(bean),
                available(bean), available(bean));

        assertThatThrownBy(missing::validate).isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("消费存储能力未完整装配")
            .hasMessageContaining("ConsumerOffsetStore");
    }

    @Test
    void shouldRejectPortWithoutAdapterMetadata() {
        AllPortsWithoutAdapter bean = mock(AllPortsWithoutAdapter.class);

        assertThatThrownBy(() -> validator(bean).validate()).isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("未实现 ConsumerStorageAdapter")
            .hasMessageContaining("CLAIM");
    }

    @Test
    void shouldRejectUndeclaredCapability() {
        AllStoragePorts bean = mock(AllStoragePorts.class);
        stubMetadata(bean, "mongo", Set.of(ConsumerStorageCapability.RETRY));

        assertThatThrownBy(() -> validator(bean).validate()).isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("ConsumerClaimStore")
            .hasMessageContaining("CLAIM");
    }

    @Test
    void shouldRejectBlankProviderId() {
        AllStoragePorts bean = mock(AllStoragePorts.class);
        stubMetadata(bean, " ", Set.of(ConsumerStorageCapability.values()));

        assertThatThrownBy(() -> validator(bean).validate()).isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("providerId");
    }

    @Test
    void shouldRejectMultipleCandidates() {
        AllStoragePorts bean = mock(AllStoragePorts.class);
        stubMetadata(bean, "mongo", Set.of(ConsumerStorageCapability.values()));
        ObjectProvider<ConsumerRetryStore> retry = mock(ObjectProvider.class);
        when(retry.getIfAvailable()).thenThrow(new NoUniqueBeanDefinitionException(ConsumerRetryStore.class));

        assertThatThrownBy(() -> validatorWithRetryProvider(bean, retry).validate())
            .isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("ConsumerRetryStore")
            .hasMessageContaining("多个候选 Bean");
    }

    @Test
    void shouldRejectMessageLifecycleProviderMismatch() {
        AllStoragePorts bean = mock(AllStoragePorts.class);
        stubMetadata(bean, "mongo", Set.of(ConsumerStorageCapability.values()));
        AllStoragePorts retryBean = mock(AllStoragePorts.class);
        stubMetadata(retryBean, "redis", Set.of(ConsumerStorageCapability.values()));

        assertThatThrownBy(() -> validator(bean, retryBean, bean, bean, bean).validate())
            .isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("MESSAGE_LIFECYCLE")
            .hasMessageContaining("CLAIM=mongo")
            .hasMessageContaining("RETRY=redis");
    }

    @Test
    void shouldRejectParkedReplayProviderMismatch() {
        AllStoragePorts bean = mock(AllStoragePorts.class);
        stubMetadata(bean, "mongo", Set.of(ConsumerStorageCapability.values()));
        AllStoragePorts parkedBean = mock(AllStoragePorts.class);
        stubMetadata(parkedBean, "redis", Set.of(ConsumerStorageCapability.values()));

        assertThatThrownBy(() -> validator(bean, bean, parkedBean, bean, bean).validate())
            .isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("PARKED_REPLAY")
            .hasMessageContaining("CLAIM=mongo")
            .hasMessageContaining("PARKED=redis");
    }

    @Test
    void shouldRejectCommitProtocolProviderMismatch() {
        AllStoragePorts bean = mock(AllStoragePorts.class);
        stubMetadata(bean, "mongo", Set.of(ConsumerStorageCapability.values()));
        AllStoragePorts offsetBean = mock(AllStoragePorts.class);
        stubMetadata(offsetBean, "redis", Set.of(ConsumerStorageCapability.values()));

        assertThatThrownBy(() -> validator(bean, bean, bean, offsetBean, bean).validate())
            .isInstanceOf(ReliableMessageConfigurationException.class)
            .hasMessageContaining("COMMIT_PROTOCOL")
            .hasMessageContaining("COMMIT=mongo")
            .hasMessageContaining("OFFSET=redis");
    }

    @Test
    void shouldAllowIndependentWorkProvider() {
        AllStoragePorts bean = mock(AllStoragePorts.class);
        stubMetadata(bean, "mongo", Set.of(ConsumerStorageCapability.values()));
        AllStoragePorts workBean = mock(AllStoragePorts.class);
        stubMetadata(workBean, "filesystem", Set.of(ConsumerStorageCapability.values()));

        assertThatCode(() -> validator(bean, bean, bean, bean, workBean).validate()).doesNotThrowAnyException();
    }

    private ConsumerStorageCapabilityValidator validator(Object bean) {
        return validator(bean, bean, bean, bean, bean);
    }

    private ConsumerStorageCapabilityValidator validator(Object claimBean, Object retryBean, Object parkedBean,
            Object offsetBean, Object workBean) {
        return new ConsumerStorageCapabilityValidator(available(claimBean), available(retryBean), available(parkedBean),
                available(claimBean), available(claimBean), available(offsetBean), available(claimBean),
                available(workBean), available(claimBean));
    }

    private ConsumerStorageCapabilityValidator validatorWithRetryProvider(Object bean,
            ObjectProvider<ConsumerRetryStore> retryProvider) {
        return new ConsumerStorageCapabilityValidator(available(bean), retryProvider, available(bean), available(bean),
                available(bean), available(bean), available(bean), available(bean), available(bean));
    }

    private void stubMetadata(ConsumerStorageAdapter adapter, String providerId,
            Set<ConsumerStorageCapability> capabilities) {
        when(adapter.providerId()).thenReturn(providerId);
        when(adapter.capabilities()).thenReturn(capabilities);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> available(Object value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn((T) value);
        return provider;
    }

    private <T> ObjectProvider<T> unavailable() {
        return mock(ObjectProvider.class);
    }

    interface AllStoragePorts extends ConsumerClaimStore, ConsumerRetryStore, ConsumerParkedStore, ConsumerBlockStore,
            ConsumerCommitLedger, ConsumerOffsetStore, ConsumerIdempotencyStore, ConsumerWorkStore,
            ConsumerRetryHandoff, ConsumerStorageAdapter {

    }

    interface AllPortsWithoutAdapter extends ConsumerClaimStore, ConsumerRetryStore, ConsumerParkedStore,
            ConsumerBlockStore, ConsumerCommitLedger, ConsumerOffsetStore, ConsumerIdempotencyStore, ConsumerWorkStore,
            ConsumerRetryHandoff {

    }

}
