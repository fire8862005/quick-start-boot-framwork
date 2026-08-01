package quick.start.boot.masking.api.exception;

/**
 * 数据掩码模块异常基类。
 */
public class MaskingException extends RuntimeException {

    public MaskingException(String message) {
        super(message);
    }

    public MaskingException(String message, Throwable cause) {
        super(message, cause);
    }

}
