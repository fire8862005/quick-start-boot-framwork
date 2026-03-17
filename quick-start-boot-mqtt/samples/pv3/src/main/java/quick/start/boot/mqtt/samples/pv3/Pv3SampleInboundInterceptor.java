package quick.start.boot.mqtt.samples.pv3;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.springframework.stereotype.Component;

/**
 * 示例入站拦截器。
 * <p>
 * 这个拦截器的作用不是做复杂校验，而是明确演示：
 * 业务侧完全可以在协议解码前，给入站报文追加自己的诊断属性。
 */
@Component
public class Pv3SampleInboundInterceptor implements InboundInterceptor {

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) {
        Map<String, Object> merged = new LinkedHashMap<>(envelope.properties());
        merged.put("sampleName", Pv3SampleConstants.SAMPLE_NAME);
        merged.put("transport", Pv3SampleConstants.TRANSPORT);
        merged.put("interceptorMarked", true);
        return envelope.withProperties(merged);
    }
}
