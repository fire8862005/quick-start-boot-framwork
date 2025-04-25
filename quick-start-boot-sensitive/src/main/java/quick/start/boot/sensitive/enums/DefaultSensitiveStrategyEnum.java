package quick.start.boot.sensitive.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 脱敏策略
 *
 * @author Yjoioooo
 * @version 3.6.0
 */
@AllArgsConstructor
@Getter
public enum DefaultSensitiveStrategyEnum {

    /**
     * 身份证脱敏
     */
    ID_CARD("id_card"),

    /**
     * 手机号脱敏
     */
    PHONE("phone"),

    /**
     * 地址脱敏
     */
    ADDRESS("address"),

    /**
     * 邮箱脱敏
     */
    EMAIL("email"),

    /**
     * 银行卡
     */
    BANK_CARD("bank_card"),

    /**
     * 中文名
     */
    CHINESE_NAME("chinese_name"),

    /**
     * 固定电话
     */
    FIXED_PHONE("fixed_phone"),

    /**
     * 用户ID
     */
    USER_ID("user_id"),

    /**
     * 密码
     */
    PASSWORD("password"),

    /**
     * ipv4
     */
    IPV4("ipv4"),

    /**
     * ipv6
     */
    IPV6("ipv6"),

    /**
     * 中国大陆车牌，包含普通车辆、新能源车辆
     */
    CAR_LICENSE("car_license"),

    /**
     * 只显示第一个字符
     */
    FIRST_MASK("first_mask"),

    /**
     * 清空为""
     */
    CLEAR("clear"),

    /**
     * 清空为null
     */
    CLEAR_TO_NULL("clear_to_null");

    private final String sensitiveStrategyName;

}
