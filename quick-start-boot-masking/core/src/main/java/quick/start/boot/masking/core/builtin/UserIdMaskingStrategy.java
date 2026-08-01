package quick.start.boot.masking.core.builtin;

import cn.hutool.core.util.DesensitizedUtil;
import quick.start.boot.masking.api.MaskingStrategy;

/** 用户标识掩码策略。 */
public final class UserIdMaskingStrategy implements MaskingStrategy {

    @Override
    public String mask(String value) {
        return value.isEmpty() ? "" : String.valueOf(DesensitizedUtil.userId());
    }

}
