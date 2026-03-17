package quick.start.boot.mqtt.samples.siv3;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.springframework.stereotype.Component;

/**
 * Spring Integration v3 示例入站拦截器。
 * <p>
 * 该拦截器只做轻量元数据标记，用来说明业务方可以在协议解码前先补充诊断信息。
 */
@Component
public class Siv3SampleInboundInterceptor implements InboundInterceptor {

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) {
        Map<String, Object> merged = new LinkedHashMap<>(envelope.properties());
        merged.put("sampleName", Siv3SampleConstants.SAMPLE_NAME);
        merged.put("transport", Siv3SampleConstants.TRANSPORT);
        // 该字段会一路进入 /sample/received，便于核对拦截器生效顺序。
        merged.put("interceptorMarked", true);
        return envelope.withProperties(merged);
    }
}
