package quick.start.boot.core.enums;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import lombok.Getter;
import quick.start.boot.core.struct.ResPayLoad;
import quick.start.boot.core.support.PayLoad;

/**
 * 服务端载荷枚举对象
 */
public enum ServerPayLoadTypeEnums {

    LOGIN(0x65, "登录回复", ResPayLoad.class),

    ;

    private static final ConcurrentHashMap<Integer, ServerPayLoadTypeEnums> dataMap = new ConcurrentHashMap<>();

    static {
        ServerPayLoadTypeEnums[] values = ServerPayLoadTypeEnums.values();
        for (ServerPayLoadTypeEnums value : values) {
            dataMap.put(value.getMsgId(), value);
        }
    }

    ServerPayLoadTypeEnums(int msgId, String desc, Class<? extends PayLoad> curClass) {
        this.msgId = msgId;
        this.desc = desc;
        this.curClass = curClass;
    }

    ServerPayLoadTypeEnums(int msgId, String desc, Class<? extends PayLoad> curClass,
            Consumer<Map<String, Object>> format) {
        this.msgId = msgId;
        this.desc = desc;
        this.curClass = curClass;
        this.format = format;
    }

    private Consumer<Map<String, Object>> format;

    /**
     * 解析成载荷
     * @param data
     * @param msgId
     * @return
     * @throws Exception
     */
    public static PayLoad parseData(byte[] data, int msgId) throws Exception {
        PayLoad result = null;
        ServerPayLoadTypeEnums value = dataMap.get(msgId);
        if (value != null && value.curClass != null) {
            Class<? extends PayLoad> infoClass = value.curClass;
            result = infoClass.newInstance();
            result.parse(data);
        }
        return result;
    }

    /**
     * map解析成载荷
     * @param param
     * @param msgId
     * @return
     * @throws Exception
     */
    public static PayLoad parseData(Map<String, Object> param, int msgId) throws Exception {
        PayLoad result = null;
        ServerPayLoadTypeEnums value = dataMap.get(msgId);
        if (value != null && value.curClass != null) {
            result = value.curClass.newInstance();
            if (value.format != null) {
                value.format.accept(param);
            }
            result.parse(param);
        }
        return result;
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

    /**
     * 格式转换
     * @return
     */
    public static void floatMapData(List<String> keys, Map<String, Object> param, int ber) {
        keys.forEach(key -> {
            Object value = param.get(key);
            if (value == null)
                return;
            float data = Float.parseFloat(param.get(key).toString()) * ber;
            param.put(key, (int) data);
        });
    }

}
