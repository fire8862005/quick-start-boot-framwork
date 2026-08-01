package quick.start.boot.masking.api;

/**
 * 决定当前属性是否需要执行数据掩码。
 */
public interface MaskingPolicy {

    boolean shouldMask(MaskingContext context);

}
