package quick.start.boot.masking.core.builtin;

import cn.hutool.core.util.DesensitizedUtil;
import quick.start.boot.masking.api.MaskingStrategy;

/** 第六版互联网协议地址掩码策略。 */
public final class Ipv6MaskingStrategy implements MaskingStrategy {

    @Override
    public String mask(String value) {
        return value.isEmpty() ? "" : DesensitizedUtil.ipv6(value);
    }

}
