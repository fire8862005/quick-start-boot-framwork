package org.dw.netty.core.protocol.strategy;

import java.util.List;

import org.dw.netty.common.protocol.CompositeProtocolDetectionStrategy;
import org.dw.netty.common.protocol.ProtocolDetectionStrategy;
import org.dw.netty.core.protocol.ProtocolDetectionRegistryCenter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import io.netty.channel.socket.SocketChannel;
import lombok.extern.slf4j.Slf4j;

/**
 * 默认组合协议检测策略实现
 * <p>
 * 按优先级顺序尝试所有注册的协议检测策略。
 * 该类从ProtocolDetectionRegistry获取所有已注册的策略，
 * 并按照优先级顺序尝试执行检测。
 *
 * @author praying
 * @date 2024/08/15
 */
@Slf4j
@Component
public class DefaultCompositeProtocolDetectionStrategy implements CompositeProtocolDetectionStrategy {

    private final ProtocolDetectionRegistryCenter registry;
    
    /**
     * 构造函数，注入ProtocolDetectionRegistry
     * 
     * @param registry 协议检测策略注册中心
     */
    @Autowired
    public DefaultCompositeProtocolDetectionStrategy(ProtocolDetectionRegistryCenter registry) {
        this.registry = registry;
    }
    
    @Override
    public String detectProtocol(SocketChannel channel) {
        List<ProtocolDetectionStrategy> strategies = registry.getStrategies();
        
        if (strategies.isEmpty()) {
            log.warn("没有可用的协议检测策略，无法检测协议");
            return null;
        }
        
        // 按顺序尝试每个策略
        for (ProtocolDetectionStrategy strategy : strategies) {
            try {
                String protocol = strategy.detectProtocol(channel);
                if (protocol != null) {
                    log.debug("使用 {} 检测到协议: {}", strategy.getName(), protocol);
                    return protocol;
                }
            } catch (Exception e) {
                log.warn("协议检测策略 {} 执行失败: {}", strategy.getName(), e.getMessage());
            }
        }
        
        log.debug("所有策略都无法检测到协议");
        return null;
    }
    
    @Override
    public String getName() {
        return "默认组合协议检测策略";
    }
    
    @Override
    public int getOrder() {
        return 0; // 最高优先级
    }
} 