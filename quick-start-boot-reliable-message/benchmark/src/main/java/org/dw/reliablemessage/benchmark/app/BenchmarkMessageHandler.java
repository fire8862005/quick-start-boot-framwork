package org.dw.reliablemessage.benchmark.app;

import org.dw.reliablemessage.api.listener.ReliableMessageHandler;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.springframework.stereotype.Component;

/**
 * benchmark 消费处理器。
 */
@Component("benchmarkMessageHandler")
public class BenchmarkMessageHandler implements ReliableMessageHandler<BenchmarkMessagePayload> {

    private final BenchmarkMessageTracker messageTracker;

    public BenchmarkMessageHandler(BenchmarkMessageTracker messageTracker) {
        this.messageTracker = messageTracker;
    }

    @Override
    public void handle(ReliableMessage<BenchmarkMessagePayload> message) {
        BenchmarkMessagePayload payload = message.getPayload();
        if (payload != null) {
            messageTracker.recordHandled(payload);
        }
    }

}
