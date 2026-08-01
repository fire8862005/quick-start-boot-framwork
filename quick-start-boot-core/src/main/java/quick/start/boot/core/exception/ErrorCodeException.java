package quick.start.boot.core.exception;

import org.apache.commons.lang3.StringUtils;

import quick.start.boot.core.enums.ErrorCodeEnums;

/**
 * 错误码类型
 */
public class ErrorCodeException extends RuntimeException {

    ErrorCodeEnums errorCodeEnums;

    int code;

    String chDesc;

    String enDesc;

    public ErrorCodeException(ErrorCodeEnums errorCodeEnums) {
        super(errorCodeEnums.getChDesc());
        this.errorCodeEnums = errorCodeEnums;
    }

    public ErrorCodeException(ErrorCodeEnums errorCodeEnums, String desc) {
        super(desc);
        this.errorCodeEnums = errorCodeEnums;
        this.chDesc = desc;
    }

    /**
     * 获取错误状态码
     * @return
     */
    public int getErrorCode() {
        return errorCodeEnums.getCode();
    }

    /**
     * 获取中文版错误信息
     * @return
     */
    public String getErrorChDesc() {
        if (StringUtils.isNotBlank(chDesc)) {
            return chDesc;
        }
        return errorCodeEnums.getChDesc();
    }

    /**
     * 获取英文版本错误信息
     * @return
     */
    public String getErrorEnDesc() {
        return errorCodeEnums.getEnDesc();
    }

}
