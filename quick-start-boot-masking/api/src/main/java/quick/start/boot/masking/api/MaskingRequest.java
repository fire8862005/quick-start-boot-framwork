package quick.start.boot.masking.api;

/**
 * 封装一次完整的数据掩码请求。
 */
public record MaskingRequest(
        MaskingContext context,
        Class<? extends MaskingPolicy> policyType) {
}
