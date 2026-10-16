package quick.start.boot.core.exception;

import java.util.Objects;

/**
 * 与传输协议无关的异常基类。技术异常继承此类；可向使用方展示的业务失败使用 BusinessException。
 */
public abstract class BaseException extends RuntimeException {

    private final ErrorCode error;

    private final String errorCode;

    protected BaseException(ErrorCode error) {
        this(error, null, null);
    }

    protected BaseException(ErrorCode error, Throwable cause) {
        this(error, null, cause);
    }

    protected BaseException(ErrorCode error, String message) {
        this(error, message, null);
    }

    protected BaseException(ErrorCode error, String message, Throwable cause) {
        super(requireText(message == null ? Objects.requireNonNull(error, "error").getMessage() : message, "message"),
                cause);
        this.error = Objects.requireNonNull(error, "error");
        this.errorCode = requireText(error.getCode(), "error.code");
        if ("0".equals(this.errorCode)) {
            throw new IllegalArgumentException("error.code must not be the reserved success code 0");
        }
    }

    public final ErrorCode getError() {
        return error;
    }

    public final String getErrorCode() {
        return errorCode;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

}
