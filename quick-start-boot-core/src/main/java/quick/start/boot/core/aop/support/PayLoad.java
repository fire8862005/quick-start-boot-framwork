package quick.start.boot.core.aop.support;

import java.util.Map;

/**
 * <p>PayLoad .
 *
 * <p>change history:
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

    int getLen();

    byte[] getBytes();

    void parse(byte[] data);

    MsgData build(int seq, int sysId, int cmpId, int msgId,  MsgDataEnums msgDataEnums);

    void parse(Map<String, Object> dataMap);
}
