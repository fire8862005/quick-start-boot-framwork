package org.dw.reliablemessage.autoconfigure;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 校验消费存储能力是否完整且属于合法的一致性组合。
 * <p>
 * 该校验器只读取窄 port Bean 和 Adapter 元数据，不参与任何存储操作，因此不会形成新的总存储门面。
 */
final class ConsumerStorageCapabilityValidator implements InitializingBean {

    private static final List<CapabilityBinding> REQUIRED_CAPABILITIES = List.of(
            new CapabilityBinding(ConsumerStorageCapability.CLAIM, ConsumerClaimStore.class),
            new CapabilityBinding(ConsumerStorageCapability.RETRY, ConsumerRetryStore.class),
            new CapabilityBinding(ConsumerStorageCapability.PARKED, ConsumerParkedStore.class),
            new CapabilityBinding(ConsumerStorageCapability.BLOCK, ConsumerBlockStore.class),
            new CapabilityBinding(ConsumerStorageCapability.COMMIT, ConsumerCommitLedger.class),
            new CapabilityBinding(ConsumerStorageCapability.OFFSET, ConsumerOffsetStore.class),
            new CapabilityBinding(ConsumerStorageCapability.IDEMPOTENCY, ConsumerIdempotencyStore.class),
            new CapabilityBinding(ConsumerStorageCapability.WORK, ConsumerWorkStore.class),
            new CapabilityBinding(ConsumerStorageCapability.RETRY_HANDOFF, ConsumerRetryHandoff.class));

    private static final List<List<ConsumerStorageCapability>> CONSISTENCY_GROUPS = List.of(
            List.of(ConsumerStorageCapability.CLAIM, ConsumerStorageCapability.IDEMPOTENCY,
                    ConsumerStorageCapability.RETRY, ConsumerStorageCapability.BLOCK,
                    ConsumerStorageCapability.RETRY_HANDOFF),
            List.of(ConsumerStorageCapability.CLAIM, ConsumerStorageCapability.PARKED),
            List.of(ConsumerStorageCapability.COMMIT, ConsumerStorageCapability.OFFSET));

    private final Map<ConsumerStorageCapability, ObjectProvider<?>> providers;

    ConsumerStorageCapabilityValidator(ObjectProvider<ConsumerClaimStore> claimStore,
            ObjectProvider<ConsumerRetryStore> retryStore, ObjectProvider<ConsumerParkedStore> parkedStore,
            ObjectProvider<ConsumerBlockStore> blockStore, ObjectProvider<ConsumerCommitLedger> commitLedger,
            ObjectProvider<ConsumerOffsetStore> offsetStore, ObjectProvider<ConsumerIdempotencyStore> idempotencyStore,
            ObjectProvider<ConsumerWorkStore> workStore, ObjectProvider<ConsumerRetryHandoff> retryHandoff) {
        this.providers = new EnumMap<>(ConsumerStorageCapability.class);
        providers.put(ConsumerStorageCapability.CLAIM, claimStore);
        providers.put(ConsumerStorageCapability.RETRY, retryStore);
        providers.put(ConsumerStorageCapability.PARKED, parkedStore);
        providers.put(ConsumerStorageCapability.BLOCK, blockStore);
        providers.put(ConsumerStorageCapability.COMMIT, commitLedger);
        providers.put(ConsumerStorageCapability.OFFSET, offsetStore);
        providers.put(ConsumerStorageCapability.IDEMPOTENCY, idempotencyStore);
        providers.put(ConsumerStorageCapability.WORK, workStore);
        providers.put(ConsumerStorageCapability.RETRY_HANDOFF, retryHandoff);
    }

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    void validate() {
        Map<ConsumerStorageCapability, String> providerIds = new EnumMap<>(ConsumerStorageCapability.class);
        for (CapabilityBinding binding : REQUIRED_CAPABILITIES) {
            Object bean = resolve(binding);
            if (!(bean instanceof ConsumerStorageAdapter adapter)) {
                throw new ReliableMessageConfigurationException("消费存储能力声明非法：" + bean.getClass().getName()
                        + " 未实现 ConsumerStorageAdapter，无法校验 " + binding.capability());
            }
            String providerId = adapter.providerId();
            if (providerId == null || providerId.isBlank()) {
                throw new ReliableMessageConfigurationException(
                        "消费存储能力声明非法：" + bean.getClass().getName() + " 的 providerId 不能为空");
            }
            Set<ConsumerStorageCapability> capabilities = adapter.capabilities();
            if (capabilities == null || capabilities.isEmpty() || capabilities.stream().anyMatch(Objects::isNull)) {
                throw new ReliableMessageConfigurationException(
                        "消费存储能力声明非法：" + bean.getClass().getName() + " 的 capabilities 不能为空且不能包含 null");
            }
            if (!capabilities.contains(binding.capability())) {
                throw new ReliableMessageConfigurationException("消费存储能力声明非法：" + bean.getClass().getName() + " 实现了 "
                        + binding.portType().getSimpleName() + "，但未声明 " + binding.capability());
            }
            providerIds.put(binding.capability(), providerId);
        }
        for (List<ConsumerStorageCapability> group : CONSISTENCY_GROUPS) {
            String expectedProvider = group.stream().map(providerIds::get).findFirst().orElseThrow();
            if (group.stream().map(providerIds::get).anyMatch(provider -> !expectedProvider.equals(provider))) {
                throw new ReliableMessageConfigurationException("消费存储能力组合非法：" + groupName(group) + " 要求 " + group
                        + " 属于同一 providerId；当前 " + describeProviders(group, providerIds));
            }
        }
    }

    private Object resolve(CapabilityBinding binding) {
        try {
            Object bean = providers.get(binding.capability()).getIfAvailable();
            if (bean == null) {
                throw new ReliableMessageConfigurationException("消费存储能力未完整装配：缺少 " + binding.portType().getSimpleName());
            }
            return bean;
        }
        catch (NoUniqueBeanDefinitionException exception) {
            throw new ReliableMessageConfigurationException(
                    "消费存储能力装配冲突：" + binding.portType().getSimpleName() + " 存在多个候选 Bean", exception,
                    Map.of("capability", binding.capability().name(), "portType", binding.portType().getName()));
        }
    }

    private String groupName(List<ConsumerStorageCapability> group) {
        if (group.contains(ConsumerStorageCapability.RETRY_HANDOFF)) {
            return "MESSAGE_LIFECYCLE";
        }
        if (group.contains(ConsumerStorageCapability.PARKED)) {
            return "PARKED_REPLAY";
        }
        return "COMMIT_PROTOCOL";
    }

    private String describeProviders(List<ConsumerStorageCapability> group,
            Map<ConsumerStorageCapability, String> providerIds) {
        return group.stream()
            .map(capability -> capability + "=" + providerIds.get(capability))
            .sorted()
            .toList()
            .toString();
    }

    private record CapabilityBinding(ConsumerStorageCapability capability, Class<?> portType) {
    }

}
