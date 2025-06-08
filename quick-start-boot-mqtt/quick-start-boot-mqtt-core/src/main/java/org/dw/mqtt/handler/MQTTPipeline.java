package org.dw.mqtt.handler;

import java.util.ArrayList;
import java.util.List;

import org.dw.mqtt.message.MQTTMessage;

/**
 * MQTT 消息处理管道
 */
public class MQTTPipeline {

    private final List<MQTTHandler> handlers = new ArrayList<>();
    private MQTTHandler first;
    private MQTTHandler last;

    /**
     * 添加处理器
     *
     * @param handler 处理器
     * @return 处理管道
     */
    public MQTTPipeline addHandler(MQTTHandler handler) {
        if (first == null) {
            first = handler;
        }
        if (last != null) {
            MQTTContext ctx = new MQTTContext(this);
            ctx.setNext(handler);
        }
        last = handler;
        handlers.add(handler);
        return this;
    }

    /**
     * 移除处理器
     *
     * @param handler 处理器
     * @return 处理管道
     */
    public MQTTPipeline removeHandler(MQTTHandler handler) {
        handlers.remove(handler);
        // 重新构建处理链
        rebuildPipeline();
        return this;
    }

    /**
     * 处理消息
     *
     * @param message MQTT 消息
     * @throws Exception 处理异常
     */
    public void process(MQTTMessage message) throws Exception {
        if (first != null) {
            MQTTContext ctx = new MQTTContext(this);
            ctx.setNext(first);
            first.handle(message, ctx);
        }
    }

    /**
     * 获取处理器列表
     *
     * @return 处理器列表
     */
    public List<MQTTHandler> getHandlers() {
        return new ArrayList<>(handlers);
    }

    /**
     * 重新构建处理链
     */
    private void rebuildPipeline() {
        if (handlers.isEmpty()) {
            first = null;
            last = null;
            return;
        }

        first = handlers.get(0);
        last = handlers.get(handlers.size() - 1);

        for (int i = 0; i < handlers.size() - 1; i++) {
            MQTTContext ctx = new MQTTContext(this);
            ctx.setNext(handlers.get(i + 1));
        }
    }
}