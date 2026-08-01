package quick.start.boot.masking.core.builtin;

import cn.hutool.core.util.DesensitizedUtil;
import quick.start.boot.masking.api.MaskingStrategy;

/** 银行卡号掩码策略。 */
public final class BankCardMaskingStrategy implements MaskingStrategy {

    @Override
    public String mask(String value) {
        return DesensitizedUtil.bankCard(value);
    }

}
