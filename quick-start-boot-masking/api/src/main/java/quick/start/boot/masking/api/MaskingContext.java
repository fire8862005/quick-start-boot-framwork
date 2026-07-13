package quick.start.boot.masking.api;

/**
 * 描述一次属性掩码决策所需的上下文。
 */
public record MaskingContext(
        Object owner,
        String propertyName,
        String value,
        Class<? extends MaskingStrategy> strategyType) {
}
