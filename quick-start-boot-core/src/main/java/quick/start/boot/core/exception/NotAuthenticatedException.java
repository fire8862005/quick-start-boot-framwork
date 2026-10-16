package quick.start.boot.core.exception;

import quick.start.boot.core.enums.CommonErrorCode;

/** 应用尚未识别到有效登录身份，由认证入口主动抛出。 */
public class NotAuthenticatedException extends BusinessException {

    public NotAuthenticatedException() {
        super(CommonErrorCode.AUTHENTICATION_REQUIRED);
    }

    public NotAuthenticatedException(Throwable cause) {
        super(CommonErrorCode.AUTHENTICATION_REQUIRED, cause);
    }

}
