package org.dw.netty.sample.message;

import com.fasterxml.jackson.annotation.JsonTypeName;

import org.dw.netty.common.message.AbstractMessage;

import lombok.Data;
import lombok.EqualsAndHashCode;

// SensorData 领域对象
@Data
@EqualsAndHashCode(callSuper = true)
@JsonTypeName("SensorDataMessage")
public class SensorDataMessage extends AbstractMessage {
    private double value;

    public SensorDataMessage(double value) {
        super();
        this.value = value;
    }

    @Override
    public String getContent() {
        return String.valueOf(this.value);
    }
}