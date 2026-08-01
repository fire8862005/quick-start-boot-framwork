package org.dw.netty.benchmark.app;

import com.fasterxml.jackson.annotation.JsonTypeName;
import org.dw.netty.api.message.AbstractMessage;

/**
 * benchmark 请求响应模式的最小响应消息。
 */
@JsonTypeName("benchmarkAck")
public class BenchmarkAckMessage extends AbstractMessage {

    private String requestId;

    private int payloadSize;

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public int getPayloadSize() {
        return payloadSize;
    }

    public void setPayloadSize(int payloadSize) {
        this.payloadSize = payloadSize;
    }

}
