package quick.start.boot.masking.core.builtin;

import cn.hutool.core.util.DesensitizedUtil;
import quick.start.boot.masking.api.MaskingStrategy;

/** 中国大陆机动车号牌掩码策略。 */
public final class CarLicenseMaskingStrategy implements MaskingStrategy {

    @Override
    public String mask(String value) {
        return DesensitizedUtil.carLicense(value);
    }

}
