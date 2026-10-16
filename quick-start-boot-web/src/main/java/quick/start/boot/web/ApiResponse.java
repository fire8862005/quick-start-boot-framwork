package quick.start.boot.web;

import java.util.Objects;

import quick.start.boot.core.exception.ErrorCode;

/**
 * HTTP 接口统一返回体。code 是业务码，与 HTTP 状态独立；不携带 Throwable 或拒绝值。
 */
public record ApiResponse<T>(String code, String msg, T data) {

    public ApiResponse {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(msg, "msg");
    }

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>("0", "成功", data);
    }

    public static ApiResponse<Void> failure(String code, String msg) {
        if ("0".equals(code)) {
            throw new IllegalArgumentException("failure code must not be the reserved success code 0");
        }
        return new ApiResponse<>(code, msg, null);
    }

    public static ApiResponse<Void> failure(ErrorCode error) {
        Objects.requireNonNull(error, "error");
        return failure(error.getCode(), error.getMessage());
    }

}
