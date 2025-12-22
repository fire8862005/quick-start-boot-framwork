package quick.start.boot.core.enums;

import java.util.concurrent.ConcurrentHashMap;

import lombok.Getter;
import quick.start.boot.core.struct.DevInfo;

/**
 * 设备信息枚举对象
 */

public enum DevInfoEnums {

    ;


    DevInfoEnums(String key,int code,String desc,Class<? extends DevInfo> curClass){
        this.key = key;
        this.code = code;
        this.desc = desc;
        this.curClass = curClass;
    }

    private static final ConcurrentHashMap<Integer, DevInfoEnums> dataMap = new ConcurrentHashMap<>();

    static {
        DevInfoEnums[] values = DevInfoEnums.values();
        for (DevInfoEnums value : values) {
            dataMap.put(value.getCode(),value);
        }
    }

    public static DevInfo parseJson(int code,String jsonStr){
        DevInfoEnums devInfoEnums = dataMap.get(code);
        if (devInfoEnums == null){
            return null;
        }
        DevInfo devInfo = JSON.parseObject(jsonStr, devInfoEnums.curClass);

        return devInfo;
    }

    public static DevInfo parseJson(int code, JSONObject jsonObject){
        DevInfoEnums devInfoEnums = dataMap.get(code);
        if (devInfoEnums == null){
            return null;
        }
        DevInfo devInfo = jsonObject.toJavaObject(devInfoEnums.curClass);

        return devInfo;
    }

    public static DevInfoEnums findEnumByCode(int code){
        return dataMap.get(code);
    }

    /**
     * 状态码
     */
    @Getter
    private int code;

    /**
     * 状态码
     */
    @Getter
    private String key;

    /**
     * 描述
     */
    private String desc;

    /**
     * 当前类对象
     */
    @Getter
    private Class<? extends DevInfo> curClass;
}
