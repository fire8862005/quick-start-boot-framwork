package quick.start.boot.core.struct;

import lombok.Getter;
import lombok.Setter;
import quick.start.boot.core.aop.annotation.CmdData;
import quick.start.boot.core.support.BasePayLoad;

/**
 * 应答结果类
 */
@Getter
@Setter
public class ResPayLoad extends BasePayLoad {

    @CmdData
    private boolean result;

}
