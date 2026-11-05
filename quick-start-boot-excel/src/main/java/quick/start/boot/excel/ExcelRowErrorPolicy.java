package quick.start.boot.excel;

/** 仅控制转换、字段约束和业务校验返回的行错误，不改变结构、资源及处理异常的中止行为。 */
public enum ExcelRowErrorPolicy {

    /** 记录错误并跳过该行，继续处理其他行。 */
    CONTINUE,

    /** 记录首个错误行后中止；不交付剩余缓冲，也不回滚已执行的批次。 */
    FAIL_FAST

}
