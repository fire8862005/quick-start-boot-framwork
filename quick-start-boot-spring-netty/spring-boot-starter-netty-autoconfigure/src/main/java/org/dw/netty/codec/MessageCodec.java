package org.dw.netty.codec;

/**
 * 消息编解码器接口，定义编解码器的标准接口
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description MessageCodec
 */
public interface MessageCodec {
    
    /**
     * 获取编解码器名称
     * 
     * @return 编解码器名称
     */
    default String getCodecName() {
        return this.getClass().getSimpleName();
    }
    
    /**
     * 获取编解码器类型
     * 
     * @return 编解码器类型
     */
    CodecType getCodecType();
    
    /**
     * 获取编解码器的优先级，数字越小优先级越高
     * 
     * @return 优先级
     */
    default int getPriority() {
        return 100;
    }
    
    /**
     * 编解码器类型枚举
     */
    enum CodecType {
        /**
         * 解码器
         */
        DECODER,
        /**
         * 编码器
         */
        ENCODER,
        /**
         * 编解码器（双向）
         */
        CODEC
    }
} 