package org.dw.netty.core.protocol;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 协议配置器注册中心
 * <p>
 * 负责管理所有协议配置器，提供统一的注册和查询接口。
 * 确保每种协议只被注册一次，并提供协议名称到配置器的映射。
 * <p>
 * 这个组件替代了原有的ProtocolRegistry，提供更强大的功能。
 *
 * @author praying
 * @date 2024/07/30
 */
@Slf4j
@Component
public class ProtocolConfiguratorRegistry {

    // 存储所有注册的配置器，按协议名称分组
    private final Map<String, ConfiguratorHolder> configuratorMap = new ConcurrentHashMap<>();
    
    /**
     * 注册协议配置器
     *
     * @param protocolName 协议名称
     * @param configurator 协议配置器
     */
    public void registerConfigurator(String protocolName, ProtocolPipelineConfigurator configurator) {
        if (protocolName == null || protocolName.trim().isEmpty()) {
            throw new IllegalArgumentException("协议名称不能为空");
        }
        if (configurator == null) {
            throw new IllegalArgumentException("协议配置器不能为null");
        }
        
        boolean isNew = !configuratorMap.containsKey(protocolName);
        
        // 创建或更新配置器持有者
        ConfiguratorHolder holder = new ConfiguratorHolder(configurator);
        configuratorMap.put(protocolName, holder);
        
        if (isNew) {
            log.info("已注册协议配置器: {} -> {}", 
                    protocolName, configurator.getClass().getSimpleName());
        } else {
            log.info("已更新协议配置器: {} -> {}", 
                    protocolName, configurator.getClass().getSimpleName());
        }

    }
    
    /**
     * 根据协议名称获取对应的配置器
     * 
     * @param protocolName 协议名称
     * @return 协议配置器，如果未注册则返回null
     */
    public ProtocolPipelineConfigurator getConfigurator(String protocolName) {
        ConfiguratorHolder holder = configuratorMap.get(protocolName);
        return holder != null ? holder.configurator : null;
    }
    
    /**
     * 获取所有可用协议的名称列表
     * 
     * @return 协议名称列表
     */
    public List<String> getAvailableProtocols() {
        return new ArrayList<>(configuratorMap.keySet());
    }
    
    /**
     * 获取协议配置器数量
     * 
     * @return 注册的协议配置器数量
     */
    public int size() {
        return configuratorMap.size();
    }
    
    /**
     * 配置器持有者，包含配置器实例和元数据
     */
    private static class ConfiguratorHolder {
        final ProtocolPipelineConfigurator configurator;
        
        ConfiguratorHolder(ProtocolPipelineConfigurator configurator) {
            this.configurator = configurator;
        }
    }
} 