package org.dw.ai.api.port;

import java.util.function.Predicate;

import org.dw.ai.api.model.AgentEvent;

/**
 * 运行时事件动态订阅入口。
 * <p>
 * 这个接口把“事件发布能力”和“临时订阅能力”分开表达，避免接入层为了注册监听器而依赖 core 里的具体实现类。
 */
public interface AgentEventSubscriptionRegistry {

    /**
     * 注册一条带过滤条件的临时监听器。
     *
     * @param filter   事件过滤条件
     * @param listener 命中的监听器
     * @return 用于取消注册的句柄
     */
    AutoCloseable registerListener(Predicate<AgentEvent> filter, AgentEventListener listener);

}
