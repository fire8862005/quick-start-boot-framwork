package quick.start.boot.json.api.exception;

import quick.start.boot.core.exception.BaseException;

/**
 * JSON 模块统一异常基类。
 */
public class JsonException extends BaseException {

    public JsonException(String errorCode, String message) {
        super(errorCode, message);
    }

    public JsonException(String errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }

}
