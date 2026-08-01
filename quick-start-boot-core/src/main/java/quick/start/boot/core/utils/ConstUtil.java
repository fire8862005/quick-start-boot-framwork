package quick.start.boot.core.utils;

import java.util.Date;
import java.util.UUID;

/**
 * 常用变量类
 */
public class ConstUtil {

    /**
     * 超管账号
     */
    public static final String SUPER_ADMIN = "superadmin";

    /**
     * 管理员账号类型
     */
    public static final String ADMIN = "admin";

    /**
     * 普通用户
     */
    public static final String NORMAL = "normal";

    /**
     * 协议帧头
     */
    public static final int CMD_HEAD = 0x5A;

    /**
     * true
     */
    public static final Boolean TRUE_VALUE = true;

    public static final String SPLIT = ",";

    public static final Integer TRUE_INT = 1;

    public static final Integer FALSE_INT = 0;

    /**
     * 初始密码
     */
    public static final String INIT_PWD = "12345678";

    /**
     * 应用ID header
     */
    public static final String HEADER_APP_ID = "APPID";

    /**
     * 获取当前时间戳
     */
    public static Long generateCurTimeStamp() {
        return System.currentTimeMillis() / 1000;
    }

    /**
     * 获取当前时间戳
     */
    public static Date generateCurDate() {
        return new Date();
    }

    /**
     * 生成UUID
     * @return
     */
    public static String generateUUID() {
        return UUID.randomUUID().toString().replaceAll("-", "");
    }

    public static void printAsText(byte[] data) {
        System.out.println("字节：" + arrayToText(data));
    }

    public static String arrayToText(byte[] data) {
        if (data == null)
            return "";
        StringBuilder builder = new StringBuilder();
        builder.append("[");
        for (byte b : data) {
            // 使用 & 0xFF 将字节转换为无符号整数
            builder.append(b);
            builder.append(",");
        }
        builder.deleteCharAt(builder.length() - 1);
        builder.append("]");
        return builder.toString();
    }

}
