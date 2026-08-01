package quick.start.boot.core.struct;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import quick.start.boot.core.aop.annotation.CmdData;
import quick.start.boot.core.support.BasePayLoad;

/**
 * 登录请求载荷
 */
@Getter
@Setter
@ToString
public class LoginReqPayLoad extends BasePayLoad {

    /**
     * 设备Sn
     */
    @CmdData(dataType = String.class, minLen = 30)
    private String devId;

    /**
     * 设备密码
     */
    @CmdData(dataType = String.class, minLen = 6)
    private String devPassword;

}
