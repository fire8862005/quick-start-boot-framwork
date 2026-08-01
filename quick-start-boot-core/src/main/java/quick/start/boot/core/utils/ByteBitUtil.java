package quick.start.boot.core.utils;

/**
 * 二进制工具类
 */
public class ByteBitUtil {

    String[] bitChars;

    boolean isLittleEndian = true;

    public ByteBitUtil() {
        bitChars = new String[] { "0", "0", "0", "0", "0", "0", "0", "0" };
    }

    public ByteBitUtil(int data) {
        bitChars = Integer.toBinaryString(data).split("");
    }

    public void set(int index, String value) {
        bitChars[calcIndex(index)] = value;
    }

    public void set(int index, String[] values) {
        for (String value : values) {
            bitChars[calcIndex(index)] = value;
            index++;
        }
    }

    private int calcIndex(int index) {
        if (!isLittleEndian) {
            return index;
        }
        return bitChars.length - index - 1;
    }

    public int getInt(int start, int len) {
        StringBuilder resultBuilder = new StringBuilder();
        for (int i = 0; i < len; i++) {
            int index = calcIndex(start + i);

            resultBuilder.append((index >= bitChars.length || index < 0) ? "0" : bitChars[index]);
        }
        if (resultBuilder.length() == 0) {
            return 0;
        }
        return Integer.parseInt(resultBuilder.reverse().toString(), 2);
    }

    public String toString() {
        StringBuilder builder = new StringBuilder();
        for (String bitChar : bitChars) {
            builder.append(bitChar);
        }
        return isLittleEndian ? builder.toString() : builder.reverse().toString();
    }

    public Byte toByte() {
        return Integer.valueOf(toString(), 2).byteValue();
    }

}
