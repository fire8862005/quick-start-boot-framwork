package org.dw.netty.sample.message;

import com.fasterxml.jackson.annotation.JsonTypeName;

import org.dw.netty.api.message.AbstractMessage;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 传感器数据消息。
 * <p>
 * 作为 Sample 中“设备遥测”场景的最小消息模型，只保留一个数值字段，
 * 目的是演示非聊天类消息同样可以进入统一协议和分发链路。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("SensorDataMessage")
public class SensorDataMessage extends AbstractMessage {

    /**
     * 传感器读数。
     */
    private double value;

    public SensorDataMessage(double value) {
        super();
        this.value = value;
    }

    @Override
    public String getContent() {
        // Sample 统一把内容转成字符串，便于日志与调试界面复用。
        return String.valueOf(this.value);
    }
}
