package annotationProcessor.util;

/**
 * <p>StringUtils .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/4/19    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/4/19 13:22
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
public interface StringUtils {


    static String uncapitalize(String str) {
        if (str == null || str.isEmpty()) {
            return str;
        }
        return str.substring(0, 1).toLowerCase() + str.substring(1);
    }

}
