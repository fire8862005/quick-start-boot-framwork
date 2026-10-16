package quick.start.boot.core.exception;

import quick.start.boot.core.enums.CommonErrorCode;

/** 当前身份缺少操作权限，由应用授权逻辑判断后抛出。 */
public class PermissionDeniedException extends BusinessException {

    public PermissionDeniedException() {
        super(CommonErrorCode.PERMISSION_DENIED);
    }

    public PermissionDeniedException(Throwable cause) {
        super(CommonErrorCode.PERMISSION_DENIED, cause);
    }

}
