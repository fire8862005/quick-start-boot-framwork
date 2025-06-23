package org.dw.netty.common.protocol;

import io.netty.channel.socket.SocketChannel;

/**
 * 组合协议检测策略接口
 * <p>
 * 定义组合多个协议检测策略的能力。
 * 组合策略会按照一定的规则（如优先级）依次尝试多个检测策略，
 * 直到找到匹配的协议或尝试完所有策略。
 *
 * @author praying
 * @date 2024/08/15
 */
public interface CompositeProtocolDetectionStrategy {
    
    /**
     * 检测SocketChannel所使用的协议
     * <p>
     * 实现可以通过分析连接的初始数据、客户端信息、
     * 连接参数等方式确定协议类型。
     * 
     * @param channel 待检测的Socket通道
     * @return 检测到的协议名称，如null表示无法确定协议
     */
    String detectProtocol(SocketChannel channel);
    
    /**
     * 获取组合策略的名称
     * 
     * @return 策略名称
     */
    String getName();
    
    /**
     * 获取组合策略的优先级
     * 数值越小优先级越高
     * 
     * @return 优先级
     */
    int getOrder();
} 