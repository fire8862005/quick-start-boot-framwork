package org.dw.netty.core.protocol;


/**
     * 协议检测处理器工厂接口
     * <p>
     * 提供一个创建协议检测处理器的工厂方法。
     */
    @FunctionalInterface
    public interface ProtocolDetectionHandlerFactory {
        
        /**
         * 创建一个新的协议检测处理器实例
         * 
         * @return 协议检测处理器
         */
        ProtocolDetectionDispatcher createHandler();
    }