package quick.start.boot.sensitive.support;

import org.springframework.stereotype.Component;

import cn.hutool.core.util.DesensitizedUtil;
import quick.start.boot.sensitive.core.SensitiveStrategy;
import quick.start.boot.sensitive.enums.DefaultSensitiveStrategyEnum;

/**
 * <p>IdCardSen .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/4/25    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/4/25 12:05
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */

@Component
public class ChineseNameSensitiveStrategy implements SensitiveStrategy {

    @Override
    public String desensitize(String original) {
        return DesensitizedUtil.chineseName(original);
    }

    @Override
    public String getSensitiveStrategyName() {
        return DefaultSensitiveStrategyEnum.CHINESE_NAME.getSensitiveStrategyName();
    }
}
