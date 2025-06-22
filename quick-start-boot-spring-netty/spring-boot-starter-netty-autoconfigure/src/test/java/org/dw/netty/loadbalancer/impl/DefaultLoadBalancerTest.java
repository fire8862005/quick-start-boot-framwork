package org.dw.netty.loadbalancer.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.dw.netty.config.LoadBalancerProperties;
import org.dw.netty.loadbalancer.LoadBalancer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * DefaultLoadBalancer 测试
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description DefaultLoadBalancerTest
 */
class DefaultLoadBalancerTest {

    private DefaultLoadBalancer loadBalancer;
    private LoadBalancerProperties properties;

    @BeforeEach
    void setUp() {
        properties = new LoadBalancerProperties();
        properties.setEnabled(true);
        properties.setStrategy(LoadBalancerProperties.Strategy.ROUND_ROBIN);
        loadBalancer = new DefaultLoadBalancer(properties);
    }

    @Test
    void testGetAverageResponseTimeTypeConversion() {
        // 添加测试节点
        DefaultLoadBalancer.LoadBalancerNode node1 = new DefaultLoadBalancer.LoadBalancerNode(
                "node1", "localhost", 8081, 1, 100, Arrays.asList("tag1"));
        DefaultLoadBalancer.LoadBalancerNode node2 = new DefaultLoadBalancer.LoadBalancerNode(
                "node2", "localhost", 8082, 1, 100, Arrays.asList("tag2"));
        
        loadBalancer.addNode(node1);
        loadBalancer.addNode(node2);
        
        // 记录一些响应时间
        node1.recordSuccess();
        node1.recordResponseTime(100);
        node1.recordSuccess();
        node1.recordResponseTime(200);
        
        node2.recordSuccess();
        node2.recordResponseTime(150);
        
        // 获取统计信息
        LoadBalancer.LoadBalancerStats stats = loadBalancer.getStats();
        
        // 验证返回类型是 long
        long averageResponseTime = stats.getAverageResponseTime();
        
        // 验证计算正确性：node1 平均 (100+200)/2=150, node2 平均 150, 总体平均 (150+150)/2=150
        assertEquals(150L, averageResponseTime);
        
        // 验证类型转换没有异常
        assertTrue(averageResponseTime >= 0);
    }

    @Test
    void testRecordResponseTimePrecision() {
        // 添加测试节点
        DefaultLoadBalancer.LoadBalancerNode node = new DefaultLoadBalancer.LoadBalancerNode(
                "node1", "localhost", 8081, 1, 100, Arrays.asList("tag1"));
        
        loadBalancer.addNode(node);
        
        // 记录响应时间，测试整数除法精度问题
        node.recordSuccess();
        node.recordResponseTime(5);  // 5ms
        node.recordSuccess();
        node.recordResponseTime(6);  // 6ms
        
        // 平均应该是 (5+6)/2 = 5.5，转换为 long 应该是 5
        assertEquals(5L, node.getAverageResponseTime());
        
        // 再添加一个响应时间
        node.recordSuccess();
        node.recordResponseTime(7);  // 7ms
        
        // 平均应该是 (5+6+7)/3 = 6
        assertEquals(6L, node.getAverageResponseTime());
    }

    @Test
    void testEmptyNodesAverageResponseTime() {
        // 测试没有节点时的平均响应时间
        LoadBalancer.LoadBalancerStats stats = loadBalancer.getStats();
        long averageResponseTime = stats.getAverageResponseTime();
        
        // 应该返回 0
        assertEquals(0L, averageResponseTime);
    }

    @Test
    void testNodeStatsAverageResponseTime() {
        // 添加测试节点
        DefaultLoadBalancer.LoadBalancerNode node = new DefaultLoadBalancer.LoadBalancerNode(
                "node1", "localhost", 8081, 1, 100, Arrays.asList("tag1"));
        
        loadBalancer.addNode(node);
        
        // 记录响应时间
        node.recordSuccess();
        node.recordResponseTime(100);
        
        // 获取节点统计信息
        LoadBalancer.LoadBalancerStats.NodeStats nodeStats = loadBalancer.getStats()
                .getNodeStats().get("node1");
        
        // 验证节点统计信息中的平均响应时间
        assertEquals(100L, nodeStats.getAverageResponseTime());
    }
} 