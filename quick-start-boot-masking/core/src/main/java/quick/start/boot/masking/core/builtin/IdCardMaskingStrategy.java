package quick.start.boot.masking.core.builtin;

import cn.hutool.core.util.DesensitizedUtil;
import quick.start.boot.masking.api.MaskingStrategy;

/** 身份证号码掩码策略。 */
public final class IdCardMaskingStrategy implements MaskingStrategy {

    @Override
    public String mask(String value) {
        return DesensitizedUtil.idCardNum(value, 3, 4);
    }

}
