package quick.start.boot.core.utils;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.springframework.util.Assert;

import quick.start.boot.core.enums.ErrorCodeEnums;
import quick.start.boot.core.exception.ErrorCodeException;

/**
 * 检查工具类
 */
public class CheckUtil {

    /**
     * CRC 循环校验
     * @return
     */
    public static boolean checkCrc(byte[] data, int crcState) {
        return calcCrc(data) == bitSize16Val(crcState);
    }

    /**
     * CRC 循环校验
     * @return
     */
    public static boolean checkCrc(byte[] data, Integer crcExtra, int crcState) {
        if (crcExtra == null) {
            return checkCrc(data, crcState);
        }
        return calcCrc(data, crcExtra) == bitSize16Val(crcState);
    }

    /**
     * CRC 循环校验
     * @return
     */
    public static boolean checkCrc(int payLen, byte[] data, int crcState) {

        return calcCrc(payLen, data) == bitSize16Val(crcState);
    }

    /**
     * CRC 循环校验
     * @return
     */
    public static boolean checkCrc(int len, byte[] data, Integer crcExtra, int crcState) {
        if (crcExtra == null) {
            return checkCrc(data, crcState);
        }
        return calcCrc(len, data, crcExtra) == bitSize16Val(crcState);
    }

    /**
     * 无符号计算
     * @param data
     * @return
     */
    public static int calcCrc(byte[] data) {
        int crcAccum = 0xffff;
        for (byte datum : data) {
            // 将一个字节的数据累加到CRC
            crcAccum = getCrcAccum(datum, crcAccum);
        }
        return bitSize16Val(crcAccum);
    }

    /**
     * 无符号计算
     * @param data
     * @return
     */
    public static int calcCrc(byte[] data, int crcExtra) {
        int crcAccum = 0xffff;
        for (byte datum : data) {
            // 将一个字节的数据累加到CRC
            crcAccum = getCrcAccum(datum, crcAccum);
        }
        crcAccum = getCrcAccum((byte) crcExtra, crcAccum);
        return bitSize16Val(crcAccum);
    }

    /**
     * 无符号计算
     * @param data
     * @return
     */
    public static int calcCrc(int len, byte[] data, int crcExtra) {
        int crcAccum = 0xffff;
        crcAccum = getCrcAccum((byte) len, crcAccum);
        for (byte datum : data) {
            // 将一个字节的数据累加到CRC
            crcAccum = getCrcAccum(datum, crcAccum);
        }
        crcAccum = getCrcAccum((byte) crcExtra, crcAccum);
        return bitSize16Val(crcAccum);
    }

    /**
     * 无符号计算
     * @param data
     * @return
     */
    public static int calcCrc(int len, byte[] data) {
        int crcAccum = 0xffff;
        crcAccum = getCrcAccum((byte) len, crcAccum);
        for (byte datum : data) {
            // 将一个字节的数据累加到CRC
            crcAccum = getCrcAccum(datum, crcAccum);
        }
        return bitSize16Val(crcAccum);
    }

    private static int getCrcAccum(byte datum, int crcAccum) {
        int tmp = bitSize8Val(datum ^ bitSize8Val(crcAccum));
        tmp = bitSize8Val((tmp << 4) ^ tmp);
        crcAccum = bitSize16Val((crcAccum >> 8) ^ (tmp << 8) ^ (tmp << 3) ^ (tmp >> 4));
        return crcAccum;
    }

    private static int bitSize8Val(int b) {
        return b & 0xff;
    }

    private static int bitSize16Val(int b) {
        return b & 0xffff;
    }

    /**
     * 检查两个字节流是否相等
     * @param data1
     * @param data2
     * @return
     */
    public static boolean checkByteEquals(byte[] data1, byte[] data2) {
        if (data1.length != data2.length) {
            return false;
        }
        for (int i = 0; i < data1.length; i++) {
            if (data1[i] != data2[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 检查不为空
     * @param object
     * @param errorCodeEnums
     */
    public static void notNull(Object object, ErrorCodeEnums errorCodeEnums) {
        if (object == null) {
            throw new ErrorCodeException(errorCodeEnums);
        }
    }

    /**
     * 检查为空
     * @param object
     * @param errorCodeEnums
     */
    public static void isNull(Object object, ErrorCodeEnums errorCodeEnums) {
        if (object != null) {
            throw new ErrorCodeException(errorCodeEnums);
        }
    }

    /**
     * 检查不为Blank
     * @param value
     * @param errorCodeEnums
     */
    public static void notBlank(String value, ErrorCodeEnums errorCodeEnums) {
        if (StringUtils.isBlank(value)) {
            throw new ErrorCodeException(errorCodeEnums);
        }
    }

    /**
     * 检查为Blank
     * @param value
     * @param errorCodeEnums
     */
    public static void isBlank(String value, ErrorCodeEnums errorCodeEnums) {
        if (StringUtils.isNotBlank(value)) {
            throw new ErrorCodeException(errorCodeEnums);
        }
    }

    /**
     * 检查为真
     * @param value
     * @param errorCodeEnums
     */
    public static void isTrue(boolean value, ErrorCodeEnums errorCodeEnums) {
        if (!value) {
            throw new ErrorCodeException(errorCodeEnums);
        }
    }

    /**
     * 检查为真
     * @param value
     * @param errorCodeEnums
     */
    public static void isTrue(boolean value, ErrorCodeEnums errorCodeEnums, String message) {
        if (!value) {
            throw new ErrorCodeException(errorCodeEnums, message);
        }
    }

    //
    /**
     * 检查不为空
     * @param object
     * @param message
     */
    public static void notNull(Object object, String message) {
        Assert.notNull(object, message);
    }

    /**
     * 检查为空
     * @param object
     * @param message
     */
    public static void isNull(Object object, String message) {
        Assert.isNull(object, message);
    }

    /**
     * 检查为Blank
     * @param value
     * @param message
     */
    public static void isBlank(String value, String message) {
        Assert.isTrue(StringUtils.isBlank(value), message);
    }

    /**
     * 检查为真
     * @param value
     * @param message
     */
    public static void isTrue(boolean value, String message) {
        Assert.isTrue(value, message);
    }

    /**
     * 检查为真
     * @param email
     * @param message
     */
    public static void validEmail(String email, String message) {
        Assert.isTrue(isValidEmail(email), message);
    }

    /**
     * 检查为真
     * @param email
     * @param errorCodeEnums
     */
    public static void validEmail(String email, ErrorCodeEnums errorCodeEnums) {
        if (!isValidEmail(email)) {
            throw new ErrorCodeException(errorCodeEnums);
        }
    }

    /**
     * 校验邮箱格式
     * @param email
     * @return
     */
    public static boolean isValidEmail(String email) {
        String STRICT_EMAIL_REGEX = "^(?i)[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}$";
        if (email == null) {
            return false;
        }
        Matcher matcher = Pattern.compile(STRICT_EMAIL_REGEX, Pattern.CASE_INSENSITIVE).matcher(email);
        return matcher.matches();
    }

    /**
     * 获取string数据
     * @param obj
     * @return
     */
    public static String toObjString(Object obj) {
        if (obj == null)
            return "";
        return obj.toString();
    }

    /**
     * 判断是否为空集合
     * @param list
     * @return
     * @param <T>
     */
    public static <T> boolean notEmpty(List<T> list) {
        return list != null && !list.isEmpty();
    }

    /**
     * 判断是否为空集合
     * @param list
     * @return
     * @param <T>
     */
    public static <T> void notEmpty(List<T> list, String message) {
        Assert.isTrue(list != null && !list.isEmpty(), message);
    }

}
