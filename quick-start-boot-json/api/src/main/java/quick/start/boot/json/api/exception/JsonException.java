package quick.start.boot.json.api.exception;

import quick.start.boot.core.exception.BaseException;
import quick.start.boot.core.exception.ErrorCode;

/**
 * JSON 模块统一异常基类。
 */
public class JsonException extends BaseException {

    public JsonException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public JsonException(ErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }

}
