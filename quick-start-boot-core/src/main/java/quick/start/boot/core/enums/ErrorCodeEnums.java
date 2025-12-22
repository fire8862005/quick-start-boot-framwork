package quick.start.boot.core.enums;

import lombok.Getter;

/**
 * 错误码枚举对象
 */
public enum ErrorCodeEnums {

    NORMAL(40001, "通用错误","通用错误"),
    ;

    ErrorCodeEnums(int code, String chDesc, String enDesc){
        this.code = code;
        this.chDesc = chDesc;
        this.enDesc = enDesc;
    }

    /**
     * 标识码
     */
    @Getter
    private int code;

    /**
     * 描述 中文版本
     */
    @Getter
    private String chDesc;


    /**
     * 描述 英文版本
     */
    @Getter
    private String enDesc;
}
