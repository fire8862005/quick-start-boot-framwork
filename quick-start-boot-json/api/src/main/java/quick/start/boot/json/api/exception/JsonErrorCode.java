package quick.start.boot.json.api.exception;

import quick.start.boot.core.exception.ErrorCode;

/** JSON 技术错误码，不代表可对外展示的业务失败。 */
public enum JsonErrorCode implements ErrorCode {

    JSON_CONFIGURATION_ERROR("4001", "JSON 配置错误"),

    JSON_SERIALIZE_ERROR("4002", "JSON 序列化失败"),

    JSON_DESERIALIZE_ERROR("4003", "JSON 反序列化失败"),

    JSON_CONVERT_ERROR("4004", "JSON 类型转换失败");

    private final String code;

    private final String message;

    JsonErrorCode(String code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public String getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }

}
