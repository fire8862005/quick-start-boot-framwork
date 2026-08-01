package quick.start.boot.masking.api.exception;

/**
 * 表示数据掩码组件配置不完整或存在冲突。
 */
public class MaskingConfigurationException extends MaskingException {

    public MaskingConfigurationException(String message) {
        super(message);
    }

}
