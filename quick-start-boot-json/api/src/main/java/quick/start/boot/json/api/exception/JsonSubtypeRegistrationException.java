package quick.start.boot.json.api.exception;

/**
 * JSON 多态子类型注册异常。
 */
public class JsonSubtypeRegistrationException extends JsonConfigurationException {

    public JsonSubtypeRegistrationException(String message) {
        super(message);
    }

    public JsonSubtypeRegistrationException(String message, Throwable cause) {
        super(message, cause);
    }

}
