package quick.start.boot.core.enums;

import lombok.Getter;
import quick.start.boot.core.struct.MavLinkMsgData;
import quick.start.boot.core.struct.MsgData;
import quick.start.boot.core.support.PayLoad;

/**
 * 通讯协议枚举对象
 */
public enum MsgDataEnums {

    MAVLINK(0xFD, 1, "MavLINK协议 v2.0", MavLinkMsgData.class),;

    MsgDataEnums(int head, int payLenSize, String desc, Class<? extends MsgData> curClass) {
        this.head = head;
        this.payLenSize = payLenSize;
        this.desc = desc;
        this.curClass = curClass;
    }

    /**
     * 生成实例对象
     * @return
     */
    public MsgData generateIns() throws InstantiationException, IllegalAccessException {
        return curClass.newInstance();
    }

    /**
     * 协议头
     */
    @Getter
    private int head;

    /**
     * 描述
     */
    @Getter
    private String desc;

    /**
     * 当前类对象
     */
    @Getter
    private Class<? extends MsgData> curClass;

    /**
     * 载荷长度
     */
    @Getter
    private int payLenSize;

    /**
     * 构建指令
     * @param seq 序列码
     * @param sysId 系统ID
     * @param cmpId 组件ID
     * @param msgId 消息ID
     * @param payLoad 发送载荷
     * @return
     */
    public MsgData build(int seq, int sysId, int cmpId, int msgId, PayLoad payLoad) throws Exception {
        MsgData msgData = curClass.newInstance();
        return msgData.build(seq, sysId, cmpId, msgId, payLoad);
    }

}
