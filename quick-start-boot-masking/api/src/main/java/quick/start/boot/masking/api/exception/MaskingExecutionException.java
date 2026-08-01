package quick.start.boot.masking.api.exception;

/**
 * 表示数据掩码决策或算法执行失败。
 */
public class MaskingExecutionException extends MaskingException {

    public MaskingExecutionException(String message, Throwable cause) {
        super(message, cause);
    }

}
