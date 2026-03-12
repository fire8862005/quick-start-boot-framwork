package org.dw.netty.core.protocol;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import lombok.extern.slf4j.Slf4j;

/**
 * 协议配置器注册表。
 * <p>
 * 仅负责保存协议名称与 {@link ProtocolPipelineConfigurator} 的映射关系，
 * 不再承担扫描 Bean 或创建配置器职责。
 * 这样可以让协议装配链路按“工厂创建、注册器归档、注册表查询”三层解耦。
 *
 * @author praying
 * @date 2024/07/30
 */
@Slf4j
public class ProtocolConfiguratorRegistry {

    // 存储所有注册的配置器，按协议名称分组
    private final Map<String, ProtocolPipelineConfigurator> configuratorMap = new ConcurrentHashMap<>();
    
    /**
     * 注册协议配置器。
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
        configuratorMap.put(protocolName, configurator);
        
        if (isNew) {
            log.info("已注册协议配置器: {} -> {}", 
                    protocolName, configurator.getClass().getSimpleName());
        } else {
            log.info("已更新协议配置器: {} -> {}", 
                    protocolName, configurator.getClass().getSimpleName());
        }

    }
    
    /**
     * 根据协议名称查询配置器。
     * 
     * @param protocolName 协议名称
     * @return 协议配置器，如果未注册则返回 null
     */
    public ProtocolPipelineConfigurator getConfigurator(String protocolName) {
        return configuratorMap.get(protocolName);
    }
    
    /**
     * 获取当前已注册协议名称，按字典序输出。
     * 
     * @return 协议名称列表
     */
    public List<String> getAvailableProtocols() {
        return configuratorMap.keySet().stream().sorted().collect(Collectors.toList());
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
     * 返回当前注册表快照，便于日志和测试断言。
     */
    public Map<String, ProtocolPipelineConfigurator> snapshot() {
        return configuratorMap.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue,
                        (left, right) -> right,
                        LinkedHashMap::new));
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
