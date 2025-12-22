package quick.start.boot.core.struct;

import lombok.Getter;
import lombok.Setter;
import quick.start.boot.core.utils.ConstUtil;

/**
 * 设备信息
 */
public abstract class DevInfo {

    @Getter
    @Setter
    private long updateTime = ConstUtil.generateCurTimeStamp();

}
