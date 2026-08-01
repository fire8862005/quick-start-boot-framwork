package org.dw.netty.benchmark.app;

import com.fasterxml.jackson.annotation.JsonTypeName;
import org.dw.netty.api.message.AbstractMessage;

/**
 * json request benchmark 消息。
 */
@JsonTypeName("jsonBenchmarkRequest")
public class JsonBenchmarkRequestMessage extends AbstractMessage {

    private String payload;

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload;
    }

}
