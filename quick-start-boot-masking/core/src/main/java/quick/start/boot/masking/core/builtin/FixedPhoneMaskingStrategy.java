package quick.start.boot.masking.core.builtin;

import cn.hutool.core.util.DesensitizedUtil;
import quick.start.boot.masking.api.MaskingStrategy;

/** 固定电话号码掩码策略。 */
public final class FixedPhoneMaskingStrategy implements MaskingStrategy {

    @Override
    public String mask(String value) {
        return DesensitizedUtil.fixedPhone(value);
    }

}
