package quick.start.boot.json.api.exception;

/**
 * JSON 对象转换异常。
 */
public class JsonConvertException extends JsonException {

    public JsonConvertException(String message, Throwable cause) {
        super(JsonErrorCode.JSON_CONVERT_ERROR, message, cause);
    }

}
