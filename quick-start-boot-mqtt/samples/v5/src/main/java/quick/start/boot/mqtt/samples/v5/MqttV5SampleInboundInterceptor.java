package quick.start.boot.mqtt.samples.v5;

import org.dw.mqtt.v5.api.MqttV5InboundInterceptor;
import org.dw.mqtt.v5.model.MqttV5InboundEnvelope;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

/**
 * 展示业务自定义入站拦截器；框架内置校验完成后记录一次入站访问。
 */
@Component
public class MqttV5SampleInboundInterceptor implements MqttV5InboundInterceptor {

    private final MqttV5SampleState state;

    public MqttV5SampleInboundInterceptor(MqttV5SampleState state) {
        this.state = state;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public boolean supports(MqttV5InboundEnvelope envelope) {
        return envelope.topic().startsWith("sample/v5/");
    }

    @Override
    public MqttV5InboundEnvelope intercept(MqttV5InboundEnvelope envelope) {
        state.recordIntercepted();
        return envelope;
    }

}
