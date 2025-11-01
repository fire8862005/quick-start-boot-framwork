package quick.start.boot.core.exception;

import lombok.Getter;

/**
 * 业务异常基类
 * <p>
 * 表示可预期的业务错误，如参数校验失败、权限不足等。
 * 此类异常会生成适当的错误响应返回给客户端，不会中断正常处理流程。
 *
 * @author praying
 * @date 2024/07/21
 */
@Getter
public class BaseException extends RuntimeException {
    
    /**
     * 错误代码
     * -- GETTER --
     *  获取错误代码
     *
     * @return 错误代码

     */
    private final String errorCode;
    
    /**
     * 默认构造函数，使用默认错误代码"BUSINESS_ERROR"
     * 
     * @param message 错误消息
     */
    public BaseException(String message) {
        super(message);
        this.errorCode = "BUSINESS_ERROR";
    }
    
    /**
     * 带错误代码的构造函数
     * 
     * @param errorCode 错误代码
     * @param message 错误消息
     */
    public BaseException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }
    
    /**
     * 带原因的构造函数，使用默认错误代码"BUSINESS_ERROR"
     * 
     * @param message 错误消息
     * @param cause 导致此异常的原因
     */
    public BaseException(String message, Throwable cause) {
        super(message, cause);
        this.errorCode = "BUSINESS_ERROR";
    }
    
    /**
     * 完整的构造函数
     * 
     * @param errorCode 错误代码
     * @param message 错误消息
     * @param cause 导致此异常的原因
     */
    public BaseException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

} 