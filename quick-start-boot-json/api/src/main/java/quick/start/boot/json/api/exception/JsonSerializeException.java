package quick.start.boot.json.api.exception;

/**
 * JSON 序列化异常。
 */
public class JsonSerializeException extends JsonException {

    public JsonSerializeException(String message, Throwable cause) {
        super("JSON_SERIALIZE_ERROR", message, cause);
    }

}
