package quick.start.boot.core.utils;

import java.nio.charset.StandardCharsets;

import org.apache.commons.lang3.StringUtils;

import lombok.Getter;
import lombok.Setter;
import quick.start.boot.core.support.PayLoad;

/**
 * 用于生成对应的字节流
 */
@Getter
@Setter
public class WriteBufferUtil {

    /**
     * 结果
     */
    private byte[] result;

    /**
     * 长度
     */
    private int len;

    /**
     * 当前游标
     */
    private int cursor;

    /**
     * 剩余位置
     */
    private int remain;

    public WriteBufferUtil(int len) {
        this.len = len;
        this.result = new byte[len];
    }

    /**
     * 写入字符串
     * @param str 字符串
     */
    public void writeStr(String str) {
        byte[] bytes = str.getBytes(StandardCharsets.US_ASCII);
        writeBytes(bytes);
    }

    /**
     * 写入字符串
     * @param str 字符串
     * @param minLen 最小长度
     */
    public void writeStr(String str, int minLen) {
        byte[] bytes = new byte[minLen];
        if (StringUtils.isNotBlank(str)) {
            bytes = str.getBytes(StandardCharsets.US_ASCII);
        }
        writeBytes(bytes, minLen);
    }

    /**
     * 写入一个字节
     * @param data
     */
    public void writeByte(byte data) {
        result[cursor] = data;
        cursor++;
    }

    /**
     * 写入布尔
     * @param data
     */
    public void writeBool(boolean data) {
        result[cursor] = data ? (byte) 0x01 : (byte) 0x00;
        cursor++;
    }

    /**
     * 增加字节流
     * @param bytes
     */
    public void writeBytes(byte[] bytes) {
        System.arraycopy(bytes, 0, result, cursor, bytes.length);
        cursor += bytes.length;
    }

    /**
     * 写入字节流
     * @param bytes 字节流
     * @param min 最小长度
     */
    public void writeBytes(byte[] bytes, int min) {
        System.arraycopy(bytes, 0, result, cursor, bytes.length);
        cursor += Math.max(bytes.length, min);
    }

    /**
     * 写入短整形
     * @param value
     */
    public void writeShort(short value) {
        byte[] bytes = CalcUtil.shortToBytes(value, true);
        writeBytes(bytes);
    }

    /**
     * 写入整形
     * @param value
     */
    public void writeInt(int value) {
        byte[] bytes = CalcUtil.intToBytes(value, true);
        writeBytes(bytes);
    }

    public static void main(String[] args) {
        byte[] bytes = CalcUtil.intToBytes(1000, true);
        ConstUtil.printAsText(bytes);
    }

    /**
     * 写入浮点型
     * @param value
     */
    public void writeFloat(float value) {
        byte[] bytes = CalcUtil.floatToBytes(value, true);
        writeBytes(bytes);
    }

    /**
     * 写入长整型
     * @param value
     */
    public void writeLong(long value) {
        byte[] bytes = CalcUtil.longToBytes(value, true);
        writeBytes(bytes);
    }

    /**
     * 写入载荷
     * @param payLoad
     */
    public void writePayLoad(PayLoad payLoad) {
        writeBytes(payLoad.getBytes(), payLoad.getLen());
    }

    /**
     * 写入双精度
     * @param value
     */
    public void writeDouble(double value) {
        byte[] bytes = CalcUtil.doubleToBytes(value, true);
        writeBytes(bytes);
    }

}
