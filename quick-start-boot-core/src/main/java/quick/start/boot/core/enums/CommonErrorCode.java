package quick.start.boot.core.enums;

import quick.start.boot.core.exception.ErrorCode;

/** 通用错误码，领域专属错误码由业务自己的枚举定义。 */
public enum CommonErrorCode implements ErrorCode {

    BUSINESS_ERROR("1001", "业务处理失败"),

    INVALID_ARGUMENT("1002", "请求参数不正确"),

    AUTHENTICATION_REQUIRED("2001", "请先登录"),

    LOGIN_EXPIRED("2002", "登录已失效，请重新登录"),

    PERMISSION_DENIED("2003", "无权执行该操作"),

    RATE_LIMITED("3001", "请求过于频繁，请稍后重试"),

    DUPLICATE_REQUEST("3002", "请求重复，请勿重复提交"),

    INTERNAL_ERROR("1003", "服务器内部错误");

    private final String code;

    private final String message;

    CommonErrorCode(String code, String message) {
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
