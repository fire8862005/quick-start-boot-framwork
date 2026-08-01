package quick.start.boot.mqtt.samples.v3;

import org.dw.mqtt.v3.api.MqttV3InboundInterceptor;
import org.dw.mqtt.v3.model.MqttV3InboundEnvelope;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/**
 * 展示业务自定义入站拦截器；框架内置校验完成后记录一次入站访问。
 */
@Component
public class MqttV3SampleInboundInterceptor implements MqttV3InboundInterceptor {

    private final MqttV3SampleState state;

    public MqttV3SampleInboundInterceptor(MqttV3SampleState state) {
        this.state = state;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public boolean supports(MqttV3InboundEnvelope envelope) {
        return envelope.topic().startsWith("sample/v3/");
    }

    @Override
    public MqttV3InboundEnvelope intercept(MqttV3InboundEnvelope envelope) {
        state.recordIntercepted();
        return envelope;
    }

}
