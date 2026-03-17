package org.dw.netty.common.support;


import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelPipeline;
import io.netty.util.concurrent.EventExecutorGroup;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class PipelineUtil {

    /**
     * 添加具有名称的处理器
     * <p>
     * 辅助方法，用于将处理器添加到管道中，并使用统一的命名约定。
     *
     * @param pipeline 要配置的通道管道
     * @param name 处理器名称
     * @param handler 处理器实例
     */
    public static void addHandler(ChannelPipeline pipeline, String name, ChannelHandler handler) {
        pipeline.addLast(name, handler);
        log.debug("【Pipeline】已添加处理器: {} -> {}", name, handler.getClass().getName());
    }

    public static void addHandler(ChannelPipeline pipeline, EventExecutorGroup executorGroup, String name, ChannelHandler handler) {
        if (executorGroup == null) {
            addHandler(pipeline, name, handler);
            return;
        }
        // 某些处理器需要切换到业务线程池执行，这里统一封装“带 executorGroup 挂载”的写法。
        pipeline.addLast(executorGroup, name, handler);
        log.debug("【Pipeline】已添加线程池处理器: {} -> {}", name, handler.getClass().getName());
    }

    /**
     * 移除处理器
     * <p>
     *
     * @param pipeline 要移除的通道管道
     * @param handler 处理器实例
     */
    public static void removeHandler(ChannelPipeline pipeline, ChannelHandler handler) {
        pipeline.remove(handler);
        log.debug("移除处理器: {}", handler.getClass().getSimpleName());
    }
}
