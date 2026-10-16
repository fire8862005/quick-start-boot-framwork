package quick.start.boot.core.exception;

import quick.start.boot.core.enums.CommonErrorCode;

/** 已有登录凭证失效，由应用认证逻辑判断后抛出。 */
public class LoginExpiredException extends BusinessException {

    public LoginExpiredException() {
        super(CommonErrorCode.LOGIN_EXPIRED);
    }

    public LoginExpiredException(Throwable cause) {
        super(CommonErrorCode.LOGIN_EXPIRED, cause);
    }

}
