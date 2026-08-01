package quick.start.boot.core.enums;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import quick.start.boot.core.struct.DevInfo;
import quick.start.boot.core.struct.LoginReqPayLoad;
import quick.start.boot.core.support.PayLoad;

/**
 * 载荷类型枚举对象
 */
@Slf4j
public enum PayLoadTypeEnums {

    LOGIN(101, "登录请求", LoginReqPayLoad.class),;

    PayLoadTypeEnums(int msgId, String desc, Class<? extends PayLoad> curClass) {
        this.msgId = msgId;
        this.desc = desc;
        this.curClass = curClass;
    }

    PayLoadTypeEnums(int msgId, String desc, Class<? extends PayLoad> curClass, DevInfoEnums devInfoEnums,
            Function<PayLoad, DevInfo> tranFun) {
        this.msgId = msgId;
        this.desc = desc;
        this.curClass = curClass;
        this.tranEnum = devInfoEnums;
        this.tranFun = tranFun;
    }

    private static final ConcurrentHashMap<Integer, PayLoadTypeEnums> dataMap = new ConcurrentHashMap<>();

    static {
        loadDataMap();
    }

    private static void loadDataMap() {
        PayLoadTypeEnums[] values = PayLoadTypeEnums.values();
        for (PayLoadTypeEnums value : values) {
            dataMap.put(value.getMsgId(), value);
        }
    }

    /**
     * 解析成载荷
     * @param data
     * @param msgId
     * @return
     * @throws Exception
     */
    public static PayLoad parseData(byte[] data, int msgId) throws Exception {
        PayLoad result = null;
        PayLoadTypeEnums value = dataMap.get(msgId);
        if (value != null && value.curClass != null) {
            Class<? extends PayLoad> infoClass = value.curClass;
            result = infoClass.newInstance();
            result.parse(data);
        }
        return result;
    }

    /**
     * 将msg数据转换为设备实时数据
     * @return
     */
    public static DevInfo tranToDevInfo(Integer msgId, PayLoad payLoad) {
        DevInfo devInfo = null;
        PayLoadTypeEnums value = dataMap.get(msgId);
        if (value != null && value.tranFun != null) {
            devInfo = value.tranFun.apply(payLoad);
        }
        return devInfo;
    }

    /**
     * 根据消息ID获取实体对象
     * @param msgId
     * @return
     */
    public static DevInfoEnums findDevInfoEnum(int msgId) {
        DevInfoEnums enums = null;
        if (dataMap.isEmpty()) {
            loadDataMap();
        }
        PayLoadTypeEnums value = dataMap.get(msgId);
        if (value != null) {
            enums = value.tranEnum;
        }
        return enums;
    }

    /**
     * 消息ID
     */
    @Getter
    private int msgId;

    /**
     * 描述
     */
    @Getter
    private String desc;

    /**
     * 当前类对象
     */
    @Getter
    private Class<? extends PayLoad> curClass;

    @Getter
    private DevInfoEnums tranEnum;

    /**
     * 转换方法
     */
    @Getter
    private Function<PayLoad, DevInfo> tranFun;

}
