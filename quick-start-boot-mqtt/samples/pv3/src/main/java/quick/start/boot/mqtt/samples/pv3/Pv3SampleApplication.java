package quick.start.boot.mqtt.samples.pv3;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Paho v3 示例启动入口。
 * <p>
 * 这个 sample 的目标不是模拟真实业务，而是把当前框架最常用的一组能力串成最小闭环：
 * - 自定义协议适配器
 * - 自定义业务处理器
 * - 自定义入站拦截器
 * - 原始 MQTT 发送
 * - 统一失败事件监听
 * - 生命周期状态查看
 */
@SpringBootApplication
public class Pv3SampleApplication {

    public static void main(String[] args) {
        SpringApplication.run(Pv3SampleApplication.class, args);
    }
}
