package quick.start.boot.masking.api;

/**
 * 数据掩码统一执行入口。
 */
public interface MaskingEngine {

    String mask(MaskingRequest request);

}
