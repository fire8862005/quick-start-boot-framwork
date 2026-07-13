package quick.start.boot.masking.core;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import quick.start.boot.masking.api.MaskingContext;
import quick.start.boot.masking.api.MaskingEngine;
import quick.start.boot.masking.api.MaskingPolicy;
import quick.start.boot.masking.api.MaskingRequest;
import quick.start.boot.masking.api.MaskingStrategy;
import quick.start.boot.masking.api.exception.MaskingConfigurationException;
import quick.start.boot.masking.api.exception.MaskingExecutionException;

/**
 * 基于类型索引的默认数据掩码引擎。
 */
public final class DefaultMaskingEngine implements MaskingEngine {

    private final Map<Class<? extends MaskingStrategy>, MaskingStrategy> strategies;
    private final Map<Class<? extends MaskingPolicy>, MaskingPolicy> policies;

    public DefaultMaskingEngine(Collection<? extends MaskingStrategy> strategies,
            Collection<? extends MaskingPolicy> policies) {
        this.strategies = indexStrategies(strategies);
        this.policies = indexPolicies(policies);
    }

    /**
     * 使用调用方解析出的稳定业务类型建立索引，供存在代理对象的装配环境使用。
     */
    public DefaultMaskingEngine(Map<Class<? extends MaskingStrategy>, MaskingStrategy> strategies,
            Map<Class<? extends MaskingPolicy>, MaskingPolicy> policies) {
        this.strategies = Map.copyOf(Objects.requireNonNull(strategies, "数据掩码策略索引不能为空"));
        this.policies = Map.copyOf(Objects.requireNonNull(policies, "数据掩码决策器索引不能为空"));
    }

    @Override
    public String mask(MaskingRequest request) {
        Objects.requireNonNull(request, "掩码请求不能为空");
        MaskingContext context = Objects.requireNonNull(request.context(), "掩码上下文不能为空");
        if (context.value() == null) {
            return null;
        }
        if (context.strategyType() == null) {
            throw new MaskingConfigurationException("数据掩码策略类型不能为空，属性：" + context.propertyName());
        }
        if (request.policyType() == null) {
            throw new MaskingConfigurationException("数据掩码决策器类型不能为空，属性：" + context.propertyName()
                    + "，策略：" + context.strategyType().getName());
        }

        MaskingPolicy policy = policies.get(request.policyType());
        if (policy == null) {
            throw configurationFailure(context, request.policyType(), "未注册数据掩码决策器");
        }
        MaskingStrategy strategy = strategies.get(context.strategyType());
        if (strategy == null) {
            throw configurationFailure(context, request.policyType(), "未注册数据掩码策略");
        }

        try {
            if (!policy.shouldMask(context)) {
                return context.value();
            }
            return strategy.mask(context.value());
        } catch (RuntimeException exception) {
            throw new MaskingExecutionException(message(context, request.policyType(), "数据掩码执行失败"), exception);
        }
    }

    private Map<Class<? extends MaskingStrategy>, MaskingStrategy> indexStrategies(
            Collection<? extends MaskingStrategy> components) {
        Map<Class<? extends MaskingStrategy>, MaskingStrategy> result = new LinkedHashMap<>();
        for (MaskingStrategy component : Objects.requireNonNull(components, "数据掩码策略集合不能为空")) {
            @SuppressWarnings("unchecked")
            Class<? extends MaskingStrategy> type = (Class<? extends MaskingStrategy>) component.getClass();
            if (result.putIfAbsent(type, component) != null) {
                throw new MaskingConfigurationException("数据掩码策略重复注册：" + type.getName());
            }
        }
        return Map.copyOf(result);
    }

    private Map<Class<? extends MaskingPolicy>, MaskingPolicy> indexPolicies(
            Collection<? extends MaskingPolicy> components) {
        Map<Class<? extends MaskingPolicy>, MaskingPolicy> result = new LinkedHashMap<>();
        for (MaskingPolicy component : Objects.requireNonNull(components, "数据掩码决策器集合不能为空")) {
            @SuppressWarnings("unchecked")
            Class<? extends MaskingPolicy> type = (Class<? extends MaskingPolicy>) component.getClass();
            if (result.putIfAbsent(type, component) != null) {
                throw new MaskingConfigurationException("数据掩码决策器重复注册：" + type.getName());
            }
        }
        return Map.copyOf(result);
    }

    private MaskingConfigurationException configurationFailure(MaskingContext context,
            Class<? extends MaskingPolicy> policyType, String reason) {
        return new MaskingConfigurationException(message(context, policyType, reason));
    }

    private String message(MaskingContext context, Class<? extends MaskingPolicy> policyType, String reason) {
        return reason + "，属性：" + context.propertyName()
                + "，策略：" + context.strategyType().getName()
                + "，决策器：" + policyType.getName();
    }
}
