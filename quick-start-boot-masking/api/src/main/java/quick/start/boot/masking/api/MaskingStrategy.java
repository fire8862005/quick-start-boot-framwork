package quick.start.boot.masking.api;

/**
 * 定义单值数据掩码算法。
 */
public interface MaskingStrategy {

    /**
     * 对原始值执行掩码处理。
     *
     * @param value 原始值
     * @return 掩码结果，允许返回 {@code null}
     */
    String mask(String value);
}
