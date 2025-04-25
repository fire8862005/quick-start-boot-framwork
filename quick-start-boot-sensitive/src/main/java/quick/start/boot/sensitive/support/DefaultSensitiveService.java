package quick.start.boot.sensitive.support;

import quick.start.boot.sensitive.core.SensitiveService;

/**
 * <p>DefaultSensitiveService .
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
 * @date 2025/4/25 14:14
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
public class DefaultSensitiveService implements SensitiveService {
    @Override
    public boolean isSensitive(String[] roleKey, String[] perms) {
        return true;
    }
}
