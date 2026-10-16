package quick.start.boot.core.exception;

/**
 * 可预期的业务失败。默认使用错误码枚举的消息，也可提供适合公开展示的业务提示。
 */
public class BusinessException extends BaseException {

    public BusinessException(ErrorCode error) {
        super(error);
    }

    public BusinessException(ErrorCode error, Throwable cause) {
        super(error, cause);
    }

    public BusinessException(ErrorCode error, String message) {
        super(error, message);
    }

    public BusinessException(ErrorCode error, String message, Throwable cause) {
        super(error, message, cause);
    }

}
