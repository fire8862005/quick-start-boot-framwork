package org.dw.netty.common.protocol;

import io.netty.channel.socket.SocketChannel;

/**
 * 协议检测策略接口
 * <p>
 * 负责在连接建立时识别客户端使用的协议类型。
 * 实现此接口的组件需要能够通过连接的初始数据或其他特征，
 * 确定应该使用哪个协议处理该连接。
 * <p>
 * 注意：如果有多个ProtocolDetectionStrategy实现，可以使用@Primary注解
 * 来标记主要实现，或者使用@ConditionalOnProperty等条件注解控制激活条件。
 *
 * @author praying
 * @date 2024/06/25
 */
public interface ProtocolDetectionStrategy {
    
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
     * 获取策略名称
     * @return 策略名称
     */
    String getName();
    
    /**
     * 获取策略优先级（数字越小优先级越高）
     * @return 优先级
     */
    int getOrder();
} 