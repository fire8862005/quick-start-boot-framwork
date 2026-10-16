package quick.start.boot.core.exception;

/**
 * 错误码契约，业务枚举实现它即可扩展；不包含 HTTP 状态等传输协议概念。 数字码使用字符串传输，框架号段与应用业务号段见仓库 README；枚举名称不作为对外错误码。
 */
public interface ErrorCode {

    String getCode();

    String getMessage();

}
