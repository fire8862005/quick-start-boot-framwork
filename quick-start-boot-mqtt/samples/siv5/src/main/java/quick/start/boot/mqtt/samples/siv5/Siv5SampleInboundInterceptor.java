package quick.start.boot.mqtt.samples.siv5;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.springframework.stereotype.Component;

/**
 * Spring Integration v5 示例入站拦截器。
 * <p>
 * 目的不是做复杂校验，而是明确演示：
 * MQTT 原始属性与业务补充属性都可以在协议解码前统一合并。
 */
@Component
public class Siv5SampleInboundInterceptor implements InboundInterceptor {

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) {
        Map<String, Object> merged = new LinkedHashMap<>(envelope.properties());
        merged.put("sampleName", Siv5SampleConstants.SAMPLE_NAME);
        merged.put("transport", Siv5SampleConstants.TRANSPORT);
        // 方便通过 /sample/received 直接确认拦截器已经命中过该报文。
        merged.put("interceptorMarked", true);
        return envelope.withProperties(merged);
    }
}
