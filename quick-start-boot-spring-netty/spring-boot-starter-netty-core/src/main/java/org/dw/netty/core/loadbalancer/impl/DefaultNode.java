package org.dw.netty.core.loadbalancer.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.dw.netty.core.loadbalancer.LoadBalancer;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;

/**
 * 默认节点实现
 * 
 * @author praying
 * @date 2024/6/13
 * @description DefaultNode
 */
@Slf4j
public class DefaultNode implements LoadBalancer.Node {
    
    @Getter
    private final String id;
    
    @Getter
    private final String host;
    
    @Getter
    private final int port;
    
    @Getter
    @Setter
    private int weight;
    
    @Getter
    @Setter
    private int maxConnections;
    
    @Getter
    @Setter
    private List<String> tags;
    
    private final AtomicBoolean available = new AtomicBoolean(true);
    private final AtomicBoolean healthy = new AtomicBoolean(true);
    private final AtomicInteger currentConnections = new AtomicInteger(0);
    
    /**
     * 构造函数
     * 
     * @param id 节点ID
     * @param host 主机地址
     * @param port 端口
     * @param weight 权重
     * @param maxConnections 最大连接数
     * @param tags 标签
     */
    public DefaultNode(String id, String host, int port, int weight, int maxConnections, List<String> tags) {
        this.id = id;
        this.host = host;
        this.port = port;
        this.weight = weight;
        this.maxConnections = maxConnections;
        this.tags = tags != null ? tags : new ArrayList<>();
    }
    
    @Override
    public boolean isAvailable() {
        return available.get() && healthy.get() && currentConnections.get() < maxConnections;
    }
    
    @Override
    public int getCurrentConnections() {
        return currentConnections.get();
    }
    
    /**
     * 设置节点可用状态
     * 
     * @param available 是否可用
     */
    public void setAvailable(boolean available) {
        this.available.set(available);
        log.debug("节点 {} 状态变更为: {}", id, available ? "可用" : "不可用");
    }
    
    /**
     * 设置节点健康状态
     * 
     * @param healthy 是否健康
     */
    public void setHealthy(boolean healthy) {
        this.healthy.set(healthy);
        log.debug("节点 {} 健康状态变更为: {}", id, healthy ? "健康" : "不健康");
    }
    
    /**
     * 获取节点健康状态
     * 
     * @return 是否健康
     */
    public boolean isHealthy() {
        return healthy.get();
    }
    
    /**
     * 增加连接数
     * 
     * @return 增加后的连接数
     */
    public int incrementConnections() {
        return currentConnections.incrementAndGet();
    }
    
    /**
     * 减少连接数
     * 
     * @return 减少后的连接数
     */
    public int decrementConnections() {
        return currentConnections.updateAndGet(current -> Math.max(0, current - 1));
    }
    
    /**
     * 设置当前连接数
     * 
     * @param connections 连接数
     */
    public void setCurrentConnections(int connections) {
        this.currentConnections.set(Math.max(0, connections));
    }
    
    @Override
    public String toString() {
        return String.format("Node[id=%s, host=%s, port=%d, weight=%d, available=%s, healthy=%s, connections=%d/%d]",
                id, host, port, weight, available.get(), healthy.get(), currentConnections.get(), maxConnections);
    }
} 