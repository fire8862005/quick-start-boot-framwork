package quick.start.boot.json.api.exception;

/**
 * JSON 反序列化异常。
 */
public class JsonDeserializeException extends JsonException {

    public JsonDeserializeException(String message, Throwable cause) {
        super(JsonErrorCode.JSON_DESERIALIZE_ERROR, message, cause);
    }

}
