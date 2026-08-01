package quick.start.boot.masking.core.builtin;

import quick.start.boot.masking.api.MaskingStrategy;

/** 将原始值替换为空值。 */
public final class NullMaskingStrategy implements MaskingStrategy {

    @Override
    public String mask(String value) {
        return null;
    }

}
