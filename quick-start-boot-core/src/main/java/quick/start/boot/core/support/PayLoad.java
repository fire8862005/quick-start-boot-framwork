package quick.start.boot.core.support;

import java.util.Map;

import quick.start.boot.core.enums.MsgDataEnums;
import quick.start.boot.core.struct.MsgData;

/**
 * <p>
 * PayLoad .
 *
 * <p>
 * change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/12/21    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/12/21 14:34
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
public interface PayLoad {

    /**
     * 获取固定长度
     * @return
     */
    int getLen();

    /**
     * 生成字节流
     * @return
     */
    byte[] getBytes();

    /**
     * 字节流生成当前对象
     * @param data
     */
    void parse(byte[] data);

    /**
     * 构建指令
     * @return
     */
    MsgData build(int seq, int sysId, int cmpId, int msgId, MsgDataEnums msgDataEnums) throws Exception;

    /**
     * 将map对象解析为当前对象参数
     * @param dataMap
     */
    void parse(Map<String, Object> dataMap);

}
