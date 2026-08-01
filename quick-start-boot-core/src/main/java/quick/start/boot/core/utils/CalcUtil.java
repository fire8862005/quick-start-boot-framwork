package quick.start.boot.core.utils;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import lombok.SneakyThrows;
import quick.start.boot.core.support.BasePayLoad;

/**
 * 计算工具类
 */
public class CalcUtil {

    /**
     * 字节转换为int
     * @param bytes
     * @param isLittleEndian
     * @return
     */
    public static int bytesToInt(byte[] bytes, boolean isLittleEndian) {
        if (bytes.length == 1) {
            return bytes[0] & 0xff;
        }
        if (bytes.length == 2) {
            return bytesToShort(bytes, isLittleEndian);
        }
        if (bytes.length == 3) {
            return bytes3ToInt(bytes, isLittleEndian);
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        buffer.order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        return buffer.getInt();
    }

    /**
     * 字节转换为int
     * @param bytes
     * @param isLittleEndian
     * @return
     */
    public static int bytes3ToInt(byte[] bytes, boolean isLittleEndian) {
        if (bytes.length != 3) {
            throw new IllegalArgumentException("Input byte array must have length 3");
        }
        // 创建4字节缓冲区并补全缺失字节
        ByteBuffer buffer = ByteBuffer.allocate(4);
        buffer.order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);

        if (isLittleEndian) {
            buffer.put(bytes).put((byte) 0); // 小端序补低位0
        }
        else {
            buffer.put((byte) 0).put(bytes); // 大端序补高位0
        }
        buffer.flip();
        return buffer.getInt();
    }

    /**
     * 字节转换为浮点数
     * @param bytes
     * @param isLittleEndian
     * @return
     */
    public static float bytesToFloat(byte[] bytes, boolean isLittleEndian) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        buffer.order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        return buffer.getFloat();
    }

    /**
     * 字节转换为长整型
     * @param bytes
     * @param isLittleEndian
     * @return
     */
    public static long bytesToLong(byte[] bytes, boolean isLittleEndian) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        buffer.order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        return buffer.getLong();
    }

    /**
     * 字节转换为sort
     * @param bytes
     * @return
     */
    public static short bytesToShort(byte[] bytes, boolean isLittleEndian) {
        return ByteBuffer.wrap(bytes).order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN).getShort();
    }

    /**
     * short 转 字节
     * @param value
     * @param isLittleEndian
     * @return
     */
    public static byte[] shortToBytes(short value, boolean isLittleEndian) {
        return ByteBuffer.allocate(2)
            .order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN)
            .putShort(value)
            .array();
    }

    /**
     * int 转 字节
     * @param value
     * @param isLittleEndian
     * @return
     */
    public static byte[] intToBytes(int value, boolean isLittleEndian) {
        return ByteBuffer.allocate(4)
            .order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN)
            .putInt(value)
            .array();
    }

    /**
     * int 转 3个字节
     * @param value
     * @param isLittleEndian
     * @return
     */
    public static byte[] int3ToBytes(int value, boolean isLittleEndian) {
        ByteBuffer buffer = ByteBuffer.allocate(4)
            .order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN)
            .putInt(value);
        byte[] result = new byte[3];
        System.arraycopy(buffer.array(), isLittleEndian ? 0 : 1, result, 0, 3);
        return result;
    }

    /**
     * float 转 字节
     * @param value
     * @param isLittleEndian
     * @return
     */
    public static byte[] floatToBytes(float value, boolean isLittleEndian) {
        return ByteBuffer.allocate(4)
            .order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN)
            .putFloat(value)
            .array();
    }

    /**
     * long 转 字节
     * @param value
     * @param isLittleEndian
     * @return
     */
    public static byte[] longToBytes(long value, boolean isLittleEndian) {
        return ByteBuffer.allocate(8)
            .order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN)
            .putLong(value)
            .array();
    }

    /**
     * double 转字节
     * @param value
     * @param isLittleEndian
     * @return
     */
    public static byte[] doubleToBytes(double value, boolean isLittleEndian) {
        return ByteBuffer.allocate(8)
            .order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN)
            .putDouble(value)
            .array();
    }

    public static byte[] charToBytes(char value, boolean isLittleEndian) {
        return ByteBuffer.allocate(2)
            .order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN)
            .putChar(value)
            .array();
    }

    public static double bytesToDouble(byte[] value, boolean isLittleEndian) {
        return ByteBuffer.wrap(value)
            .order(isLittleEndian ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN)
            .getDouble();
    }

    /**
     * 从对象中提取指定位范围并转换为int
     * @param obj 要提取的对象
     * @param startBit 起始位(0-based, 从最低位开始)
     * @param endBit 结束位(包含)
     * @return 提取的位组成的int值
     * @throws Exception
     */
    public static int extractBitsToInt(Object obj, int startBit, int endBit, boolean isLittleEndian) throws Exception {
        if (startBit < 0 || endBit < 0 || startBit > endBit) {
            throw new IllegalArgumentException("Invalid bit range");
        }

        // 获取对象的字节数组表示
        byte[] bytes = objectToBytes(obj, isLittleEndian);

        // 计算总位数
        int totalBits = bytes.length * 8;
        if (endBit >= totalBits) {
            throw new IllegalArgumentException("End bit exceeds object size");
        }

        int result = 0;
        int bitCount = endBit - startBit + 1;

        for (int i = 0; i < bitCount; i++) {
            int currentBit = startBit + i;
            int byteIndex;
            if (isLittleEndian) {
                byteIndex = currentBit / 8; // 计算字节索引(小端序)
            }
            else {
                byteIndex = bytes.length - 1 - (currentBit / 8); // 计算字节索引(大端序)
            }
            int bitInByte = currentBit % 8; // 计算字节内的位索引

            // 获取指定位的值
            boolean bitValue = ((bytes[byteIndex] >> bitInByte) & 1) == 1;

            // 设置结果中的对应位
            if (bitValue) {
                result |= (1 << i);
            }
        }

        return result;
    }

    /**
     * 将字节转换为包含8个BitSet的List，每个BitSet对应一位（从高位到低位）
     * @param b 输入字节
     * @return List<BitSet> 每个元素是一个仅含1位的BitSet
     */
    public static List<BitSet> byteToBitSetList(byte b) {
        List<BitSet> list = new ArrayList<>(8);
        // 低位（第0位）到从高位（第7位）遍历每个bit
        for (int i = 0; i <= 7; i++) {
            // 提取第i位的值（1或0）
            BitSet bitSet = new BitSet(1); // 创建容量为1的BitSet
            bitSet.set(((b >> i) & 1));
            list.add(bitSet);
        }
        return list;
    }

    /**
     * 将对象转换为字节数组
     * @param obj 要转换的对象
     * @return 对象的字节数组表示
     * @throws Exception
     */
    public static byte[] objectToBytes(Object obj, boolean isLittleEndian) throws Exception {
        if (obj == null) {
            throw new IllegalArgumentException("对象不能为空");
        }

        // 处理基本类型
        if (obj instanceof Integer) {
            return intToBytes((Integer) obj, isLittleEndian);
        }
        else if (obj instanceof Long) {
            return longToBytes((Long) obj, isLittleEndian);
        }
        else if (obj instanceof Short) {
            return shortToBytes((Short) obj, isLittleEndian);
        }
        else if (obj instanceof Byte) {
            return new byte[] { (Byte) obj };
        }
        else if (obj instanceof Float) {
            return floatToBytes((Float) obj, isLittleEndian);
        }
        else if (obj instanceof Double) {
            return doubleToBytes((Double) obj, isLittleEndian);
        }
        else if (obj instanceof Character) {
            return charToBytes((Character) obj, isLittleEndian);
        }
        else if (obj instanceof Boolean) {
            return new byte[] { (byte) (((Boolean) obj) ? 1 : 0) };
        }

        // 处理自定义对象 - 使用反射获取所有字段的字节
        ByteBuffer buffer = ByteBuffer.allocate(1024); // 初始容量
        for (Field field : obj.getClass().getDeclaredFields()) {
            field.setAccessible(true);
            Object value = field.get(obj);
            byte[] fieldBytes = objectToBytes(value, isLittleEndian);
            buffer.put(fieldBytes);
        }

        byte[] result = new byte[buffer.position()];
        buffer.flip();
        buffer.get(result);
        return result;
    }

    public static byte[] hexStringToByteArray(String hexStr) {

        if (hexStr != null) {
            hexStr = hexStr.replaceAll(" ", "");
        }

        if (hexStr == null || hexStr.length() % 2 != 0) {
            throw new IllegalArgumentException("Invalid hex string");
        }

        hexStr = hexStr.toLowerCase();
        int len = hexStr.length();
        byte[] data = new byte[len / 2];

        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hexStr.charAt(i), 16) << 4)
                    + Character.digit(hexStr.charAt(i + 1), 16));
        }
        return data;
    }

    /**
     * ascii 码字节流转换为 可视化字符串
     * @param bytes
     * @return
     */
    public static String ascBytesToVisString(byte[] bytes) {
        if (bytes == null) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            // 只保留可打印ASCII字符(32-126)
            if (b >= 32 && b <= 126) {
                sb.append((char) b);
            }
        }
        return sb.toString().trim();
    }

    /**
     * 获取class的字节流长度
     * @return
     */
    @SneakyThrows
    public static int getByteLen(Class<?> dataType) {
        int total = 0;
        if (dataType == byte.class || dataType == Byte.class) {
            total++;
        }
        else if (dataType == boolean.class || dataType == Boolean.class) {
            total++;
        }
        else if (dataType == short.class || dataType == Short.class) {
            total += 2;
        }
        else if (dataType == int.class || dataType == Integer.class) {
            total += 4;
        }
        else if (dataType == float.class || dataType == Float.class) {
            total += 4;
        }
        else if (dataType == double.class || dataType == Double.class) {
            total += 8;
        }
        else if (dataType == long.class || dataType == Long.class) {
            total += 8;
        }
        else if (BasePayLoad.class.isAssignableFrom(dataType)) {
            // 判断是否为BasePayLoad 实现类
            BasePayLoad basePayLoad = (BasePayLoad) dataType.newInstance();
            total += basePayLoad.getLen();
        }
        return total;
    }

    /**
     * MD5加密算法
     * @param input
     * @return
     */
    public static String MD5(String input) {
        try {
            // 创建MD5 MessageDigest 实例
            MessageDigest md = MessageDigest.getInstance("MD5");
            // 使用指定的字节更新摘要
            md.update(input.getBytes());
            // 获取计算之后的字节数组
            byte[] digest = md.digest();
            // 将字节数组转换为十六进制字符串
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        }
        catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e); // 不应该发生，因为MD5是标准的算法名
        }
    }

    // 得到随机字符
    public static String randomStr(int n) {
        String str1 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz1234567890";
        String str2 = "";
        int len = str1.length() - 1;
        double r;
        for (int i = 0; i < n; i++) {
            r = (Math.random()) * len;
            str2 = str2 + str1.charAt((int) r);
        }
        return str2;
    }

    public static String randomNumberStr(int n) {
        String str1 = "1234567890" + System.currentTimeMillis();
        String str2 = "";
        int len = str1.length() - 1;
        double r;
        for (int i = 0; i < n; i++) {
            r = (Math.random()) * len;
            str2 = str2 + str1.charAt((int) r);
        }
        return str2;
    }

}
