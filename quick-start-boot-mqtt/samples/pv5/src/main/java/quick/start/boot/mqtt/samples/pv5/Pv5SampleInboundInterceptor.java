package quick.start.boot.mqtt.samples.pv5;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dw.mqtt.api.model.MqttInboundEnvelope;
import org.dw.mqtt.api.spi.InboundInterceptor;
import org.springframework.stereotype.Component;

/**
 * Paho v5 示例入站拦截器。
 * <p>
 * 这里演示“在协议解码前追加诊断属性”的做法，
 * 方便对照 v5 原生属性和业务侧补充属性会如何一起进入后续链路。
 */
@Component
public class Pv5SampleInboundInterceptor implements InboundInterceptor {

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public MqttInboundEnvelope intercept(MqttInboundEnvelope envelope) {
        Map<String, Object> merged = new LinkedHashMap<>(envelope.properties());
        merged.put("sampleName", Pv5SampleConstants.SAMPLE_NAME);
        merged.put("transport", Pv5SampleConstants.TRANSPORT);
        // 用固定标记帮助验证：这个拦截器是否真的在业务处理前执行过。
        merged.put("interceptorMarked", true);
        return envelope.withProperties(merged);
    }
}
