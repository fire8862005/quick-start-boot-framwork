package quick.start.boot.core.struct;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import quick.start.boot.core.constant.CRC;
import quick.start.boot.core.enums.MsgDataEnums;
import quick.start.boot.core.utils.CalcUtil;
import quick.start.boot.core.utils.CheckUtil;
import quick.start.boot.core.utils.ReadBufferUtil;

/**
 * mavlink 协议
 */
@Getter
@Setter
@ToString
public class MavLinkMsgData extends MsgData {

    /**
     * 不兼容标志
     */
    private int incFlags;

    /**
     * 兼容标志
     */
    private int cmpFlags;

    /**
     * 头部
     */
    private int head = 0xFD;

    /**
     * 将字节流解析为当前对象 从载荷长度后面开始
     * @param data
     * @return
     */
    @Override
    public boolean parse(byte[] data) throws Exception {

        printAsText(data);
        ReadBufferUtil readBufferUtil = new ReadBufferUtil();
        readBufferUtil.append(data);

        byte[] read = readBufferUtil.read(this.getPayLen() + 8);

        ReadBufferUtil payloadRead = new ReadBufferUtil();
        payloadRead.append(read);
        // 载荷长度
        // payloadRead.readByte();
        this.setIncFlags(payloadRead.readByte() & 0xff);
        this.setCmpFlags(payloadRead.readByte() & 0xff);
        this.setSeq(payloadRead.readByte());
        this.setSysId(payloadRead.readByte());
        this.setCmpId(payloadRead.readByte());
        this.setMsgId(payloadRead.readInt3(true));
        this.setPayLoadBytes(payloadRead.read(this.getPayLen()));
        this.setCrcData(readBufferUtil.readShort(true));

        Integer crcExtra = CRC.MAVLINK_MESSAGE_CRCS.get(this.getMsgId());
        printAsText(this.getPayLoadBytes());
        if (!CheckUtil.checkCrc(this.getPayLen(), read, crcExtra, this.getCrcData())) {
            return false;
        }

        return true;
    }

    public static void printAsText(byte[] data) {
        StringBuilder builder = new StringBuilder();
        builder.append("[");
        for (byte b : data) {
            // 使用 & 0xFF 将字节转换为无符号整数
            builder.append(b);
            builder.append(",");
        }
        builder.deleteCharAt(builder.length() - 1);
        builder.append("]");
        System.out.println("解析数据：" + builder);
    }

    @Override
    public byte[] getBytes() {
        int totalLen = getLen();
        byte[] result = new byte[totalLen];
        // 帧头
        result[0] = (byte) MsgDataEnums.MAVLINK.getHead();
        // 载荷长度
        result[1] = (byte) getPayLen();
        // 不兼容标志
        result[2] = (byte) getIncFlags();
        // 兼容标志
        result[3] = (byte) getCmpFlags();
        // 序列码
        result[4] = (byte) getSeq();
        // 系统ID
        result[5] = (byte) getSysId();
        // 组件ID
        result[6] = (byte) getCmpId();
        // 消息ID
        byte[] bytes = CalcUtil.int3ToBytes(getMsgId(), true);
        System.arraycopy(bytes, 0, result, 7, bytes.length);
        // 载荷
        System.arraycopy(getPayLoadBytes(), 0, result, 7 + bytes.length, getPayLoadBytes().length);
        // CRC
        int crcLen = totalLen - 3;
        byte[] calcByte = new byte[crcLen];
        System.arraycopy(result, 1, calcByte, 0, crcLen);
        Integer crcExtra = CRC.MAVLINK_MESSAGE_CRCS.getOrDefault(this.getMsgId(), 0);
        this.setCrcData(CheckUtil.calcCrc(calcByte, crcExtra));
        byte[] crc = CalcUtil.shortToBytes((short) getCrcData(), true);
        result[totalLen - 2] = crc[0];
        result[totalLen - 1] = crc[1];
        return result;
    }

    @Override
    public int getLen() {
        return 12 + getPayLen();
    }

}
