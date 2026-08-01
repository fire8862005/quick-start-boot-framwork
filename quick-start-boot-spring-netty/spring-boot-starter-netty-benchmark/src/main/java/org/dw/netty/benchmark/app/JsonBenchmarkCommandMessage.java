package org.dw.netty.benchmark.app;

import com.fasterxml.jackson.annotation.JsonTypeName;
import org.dw.netty.api.message.AbstractMessage;

/**
 * json command benchmark 消息。
 */
@JsonTypeName("jsonBenchmarkCommand")
public class JsonBenchmarkCommandMessage extends AbstractMessage {

    private String payload;

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }

}
