package quick.start.boot.masking.core.builtin;

import quick.start.boot.masking.api.MaskingStrategy;

/** 将原始值替换为空字符串。 */
public final class EmptyStringMaskingStrategy implements MaskingStrategy {

    @Override
    public String mask(String value) {
        return "";
    }

}
