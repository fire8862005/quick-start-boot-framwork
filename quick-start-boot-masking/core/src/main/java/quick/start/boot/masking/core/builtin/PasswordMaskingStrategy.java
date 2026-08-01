package quick.start.boot.masking.core.builtin;

import cn.hutool.core.util.DesensitizedUtil;
import quick.start.boot.masking.api.MaskingStrategy;

/** 密码掩码策略。 */
public final class PasswordMaskingStrategy implements MaskingStrategy {

    @Override
    public String mask(String value) {
        return DesensitizedUtil.password(value);
    }

}
