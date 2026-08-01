package quick.start.boot.masking.core.builtin;

import quick.start.boot.masking.api.MaskingContext;
import quick.start.boot.masking.api.MaskingPolicy;

/** 默认对标记属性执行掩码。 */
public final class AlwaysMaskingPolicy implements MaskingPolicy {

    @Override
    public boolean shouldMask(MaskingContext context) {
        return true;
    }

}
