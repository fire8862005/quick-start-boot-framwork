package org.dw.ai.orchestration.liteflow;

import org.dw.ai.api.model.AgentState;

import com.yomahub.liteflow.slot.DefaultContext;
import quick.start.boot.core.attribute.AttributeKey;

/**
 * LiteFlow 执行上下文，统一承载 AgentState。
 */
public class AgentFlowContext extends DefaultContext {

    private AgentState state;

    public AgentState getState() {
        return state;
    }

    public void setState(AgentState state) {
        this.state = state;
    }

    /**
     * 使用通用属性键写入 LiteFlow 上下文数据。
     *
     * @param key 数据键
     * @param value 数据值
     * @param <T> 值类型
     */
    public <T> void setData(AttributeKey<T> key, T value) {
        super.setData(key.name(), value);
    }

    /**
     * 使用通用属性键读取 LiteFlow 上下文数据。
     *
     * @param key 数据键
     * @param <T> 值类型
     * @return 数据值
     */
    public <T> T getData(AttributeKey<T> key) {
        return key.cast(super.getData(key.name()));
    }

}
