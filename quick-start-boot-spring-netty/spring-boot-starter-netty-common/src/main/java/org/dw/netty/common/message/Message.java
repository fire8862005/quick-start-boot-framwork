package org.dw.netty.common.message;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;
import com.fasterxml.jackson.annotation.JsonTypeInfo.Id;

/**
 * 消息接口，所有业务消息的根接口
 * <p>
 * 使用NAME类型的类型标识符，允许通过messageTypeCustomizer自动注册子类型，
 * 或通过@JsonTypeName手动指定类型名称。
 * <p>
 * 具体的子类可以:
 * 1. 使用@JsonTypeName("your-custom-name")注解指定类型名称
 * 2. 不使用注解，则默认使用类名的小写作为类型名称
 *
 * @author praying
 * @date 2024/07/15
 */
@JsonTypeInfo(
    use = Id.NAME,                // 使用逻辑名称作为类型标识符
    include = As.PROPERTY,        // 作为常规属性包含类型信息
    property = "messageType"      // 类型信息的属性名
)
public interface Message {

    /**
     * 获取链路追踪 ID
     *
     * @return 链路追踪唯一标识符
     */
    String getTraceId();

    /**
     * 获取消息ID
     * 
     * @return 消息唯一标识符
     */
    String getId();

    /**
     * 获取消息时间戳
     * 
     * @return 消息创建时间的时间戳(毫秒)
     */
    long getTimestamp();

    /**
     * 获取消息的文本内容（可选）
     *
     * @return 消息内容，若不适用则返回 null 或空字符串
     */
    default String getContent() {
        return null; // 默认实现，子类可覆盖
    }

    /**
     * 获取消息类型
     *
     * 该方法仅用于框架运行时识别消息处理器类型，不参与 JSON 负载序列化。
     *
     * @return 消息类型，若不适用则返回 null
     */
    @JsonIgnore
    default Class<? extends Message> getMessageType() {
        return null;
    }
}
