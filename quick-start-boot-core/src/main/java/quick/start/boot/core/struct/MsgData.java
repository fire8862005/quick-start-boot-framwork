package quick.start.boot.core.struct;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import quick.start.boot.core.enums.PayLoadTypeEnums;
import quick.start.boot.core.enums.ServerPayLoadTypeEnums;
import quick.start.boot.core.support.PayLoad;
import quick.start.boot.core.utils.CalcUtil;
import quick.start.boot.core.utils.CheckUtil;
import quick.start.boot.core.utils.ConstUtil;
import quick.start.boot.core.utils.ReadBufferUtil;

/**
 * 消息结构体
 */
@Getter
@Setter
@ToString
public class MsgData {

    /**
     * 最小数据长度
     */
    private final static int MIN_LENGTH = 10;

    /**
     * 当前是客户端消息
     */
    private boolean client = true;

    /**
     * 帧头
     */
    private int head = 0x5A;

    /**
     * 数据长度
     */
    private int payLen;

    /**
     * 序列码
     */
    private int seq;

    /**
     * 系统ID
     */
    private int sysId;

    /**
     * 组件ID
     */
    private int cmpId;

    /**
     * 消息ID
     */
    private int msgId;

    /**
     * 数据载荷
     */
    private PayLoad payLoad;

    /**
     * 数据载荷元数据
     */
    private byte[] payLoadBytes;

    /**
     * 校验码
     */
    private int crcData;

    /**
     * 设置载荷
     * @param payLoad
     */
    public void setPayLoad(PayLoad payLoad) {
        this.payLoad = payLoad;
        this.payLoadBytes = payLoad.getBytes();
        this.payLen = this.payLoadBytes.length;
    }

    /**
     * 设置载荷时转换为对应的载荷
     * @param payLoadBytes
     */
    public void setPayLoadBytes(byte[] payLoadBytes) throws Exception {
        this.payLoadBytes = payLoadBytes;
        if (client) {
            // 客户端消息
            this.payLoad = PayLoadTypeEnums.parseData(payLoadBytes, msgId);
        }
        else {
            // 服务端消息
            this.payLoad = ServerPayLoadTypeEnums.parseData(payLoadBytes, msgId);
        }

        this.payLen = this.payLoadBytes.length;
    }

    /**
     * 获取当前对象的字节流
     * @return 字节流
     */
    public byte[] getBytes() {
        int totalLen = payLoadBytes.length + 9;
        byte[] result = new byte[totalLen];
        // 帧头
        result[0] = ConstUtil.CMD_HEAD;
        // 载荷长度
        byte[] payloadLen = CalcUtil.shortToBytes((short) payLoadBytes.length, true);
        result[1] = payloadLen[0];
        result[2] = payloadLen[1];
        // 序列码
        result[3] = (byte) seq;
        // 系统ID
        result[4] = (byte) sysId;
        // 组件ID
        result[5] = (byte) cmpId;
        // 消息ID
        result[6] = (byte) msgId;
        // 载荷
        System.arraycopy(payLoadBytes, 0, result, 7, payLoadBytes.length);
        // CRC
        int crcLen = totalLen - 3;
        byte[] calcByte = new byte[crcLen];
        System.arraycopy(result, 1, calcByte, 0, crcLen);
        this.crcData = CheckUtil.calcCrc(calcByte);
        byte[] crc = CalcUtil.shortToBytes((short) crcData, true);
        result[totalLen - 2] = crc[0];
        result[totalLen - 1] = crc[1];
        return result;
    }

    /**
     * 将字节流解析为当前对象 从载荷长度后面开始
     * @param data
     * @return
     */
    public boolean parse(byte[] data) throws Exception {
        MsgData curMsgData = this;
        ReadBufferUtil readBufferUtil = new ReadBufferUtil();
        readBufferUtil.append(data);

        byte[] read = readBufferUtil.read(curMsgData.getPayLen() + 5);

        ReadBufferUtil payloadRead = new ReadBufferUtil();
        payloadRead.append(read);
        // 长度已读取 不在读取
        // payloadRead.readShort(true);

        curMsgData.setSeq(payloadRead.readByte());
        curMsgData.setSysId(payloadRead.readByte());
        curMsgData.setCmpId(payloadRead.readByte());
        curMsgData.setMsgId(payloadRead.readByte());
        curMsgData.setPayLoadBytes(payloadRead.read(curMsgData.getPayLen()));
        curMsgData.setCrcData(readBufferUtil.readShort(true));

        if (!CheckUtil.checkCrc(this.getPayLen(), read, curMsgData.getCrcData())) {
            return false;
        }

        return true;
    }

    /**
     * 构建消息
     * @param seq 序列码
     * @param sysId 系统ID
     * @param cmpId 组件ID
     * @param msgId 消息ID
     * @param payLoad 载荷
     * @return
     */
    public MsgData build(int seq, int sysId, int cmpId, int msgId, PayLoad payLoad) {
        MsgData msgData = this;
        msgData.setSeq(seq);
        msgData.setSysId(sysId);
        msgData.setCmpId(cmpId);
        msgData.setMsgId(msgId);
        msgData.setPayLoad(payLoad);
        return msgData;
    }

    /**
     * 获取长度
     * @return
     */
    public int getLen() {
        return 1 + 2 + 1 + 1 + 1 + 1 + payLen + 2;
    }

}
