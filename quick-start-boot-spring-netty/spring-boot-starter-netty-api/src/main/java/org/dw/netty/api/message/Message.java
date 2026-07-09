package org.dw.netty.api.message;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;
import com.fasterxml.jackson.annotation.JsonTypeInfo.Id;

/**
 * Netty 业务消息公开根接口。
 * <p>
 * 业务侧、协议映射器和运行时分发器统一以该接口作为消息模型边界，
 * 避免应用代码依赖框架内部 common/core 包。
 */
@JsonTypeInfo(
        use = Id.NAME,
        include = As.PROPERTY,
        property = "messageType"
)
public interface Message {

    /**
     * 获取链路追踪 ID。
     *
     * @return 链路追踪唯一标识；不适用时可返回 {@code null}
     */
    String getTraceId();

    /**
     * 获取消息唯一标识。
     *
     * @return 消息 ID
     */
    String getId();

    /**
     * 获取消息创建时间戳。
     *
     * @return 毫秒时间戳
     */
    long getTimestamp();

    /**
     * 获取文本内容。
     *
     * @return 文本内容；非文本消息可返回 {@code null}
     */
    default String getContent() {
        return null;
    }

    /**
     * 获取运行时消息类型。
     * <p>
     * 该信息只服务于处理器路由，不写入 JSON 负载。
     *
     * @return 消息类型；默认由具体实现决定
     */
    @JsonIgnore
    default Class<? extends Message> getMessageType() {
        return null;
    }
}
