package org.dw.netty.common.protocol;

import org.dw.netty.common.constant.ChannelAttributes;

import io.netty.buffer.ByteBuf;
import io.netty.channel.socket.SocketChannel;
import lombok.extern.slf4j.Slf4j;

/**
 * 协议检测策略抽象基类
 * <p>
 * 提供通用的协议检测实现，简化具体策略的开发
 *
 * @author praying
 * @date 2024/08/05
 */
@Slf4j
public abstract class AbstractProtocolDetectionStrategy implements ProtocolDetectionStrategy {
    
    @Override
    public String detectProtocol(SocketChannel channel) {
        // 获取缓冲区数据
        ByteBuf buffer = channel.attr(ChannelAttributes.BUFFERED_DATA).get();
        if (buffer == null || !buffer.isReadable()) {
            return null;
        }
        
        try {
            // 调用子类实现的缓冲区检测方法
            return detectProtocolFromBuffer(buffer);
        } catch (Exception e) {
            log.warn("协议检测失败: {}", e.getMessage());
            return null;
        }
    }
    
    /**
     * 从缓冲区检测协议类型
     * 
     * @param buffer 缓冲区数据
     * @return 检测到的协议名称，如果无法检测则返回null
     */
    protected abstract String detectProtocolFromBuffer(ByteBuf buffer);
    
    /**
     * 获取策略名称，默认为类的简单名称
     */
    @Override
    public String getName() {
        return this.getClass().getSimpleName();
    }
    
    /**
     * 默认优先级为50（中等）
     */
    @Override
    public int getOrder() {
        return 50;
    }
    
    /**
     * 返回策略的友好名称
     */
    @Override
    public String toString() {
        return getName() + " (优先级: " + getOrder() + ")";
    }
} 