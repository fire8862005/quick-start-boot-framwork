package quick.start.boot.json.api.exception;

/**
 * JSON 配置异常。
 */
public class JsonConfigurationException extends JsonException {

    public JsonConfigurationException(String message) {
        super(JsonErrorCode.JSON_CONFIGURATION_ERROR, message);
    }

    public JsonConfigurationException(String message, Throwable cause) {
        super(JsonErrorCode.JSON_CONFIGURATION_ERROR, message, cause);
    }

}
