package org.dw.netty.loadbalancer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.dw.netty.config.LoadBalancerProperties;
import org.dw.netty.loadbalancer.impl.DefaultLoadBalancer;
import org.dw.netty.loadbalancer.strategy.LoadBalancerStrategy;
import org.dw.netty.loadbalancer.strategy.impl.LeastConnectionsStrategy;
import org.dw.netty.loadbalancer.strategy.impl.RandomStrategy;
import org.dw.netty.loadbalancer.strategy.impl.RoundRobinStrategy;
import org.dw.netty.loadbalancer.strategy.impl.WeightedRoundRobinStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 负载均衡测试
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description LoadBalancerTest
 */
@ExtendWith(MockitoExtension.class)
class LoadBalancerTest {
    
    @Mock
    private LoadBalancerProperties properties;
    
    private DefaultLoadBalancer loadBalancer;
    private List<LoadBalancerStrategy> strategies;
    
    @BeforeEach
    void setUp() {
        strategies = Arrays.asList(
                new RoundRobinStrategy(),
                new RandomStrategy(),
                new LeastConnectionsStrategy(),
                new WeightedRoundRobinStrategy()
        );
        
        when(properties.isEnabled()).thenReturn(true);
        when(properties.getStrategy()).thenReturn(LoadBalancerProperties.Strategy.ROUND_ROBIN);
        
        loadBalancer = new DefaultLoadBalancer(properties);
        
        // 添加测试节点
        addTestNodes();
    }
    
    @Test
    void testRoundRobinStrategy() {
        when(properties.getStrategy()).thenReturn(LoadBalancerProperties.Strategy.ROUND_ROBIN);
        
        LoadBalancer.LoadBalancerContext context = createTestContext("client1");
        
        // 测试轮询选择
        LoadBalancer.Node node1 = loadBalancer.selectNode(context);
        LoadBalancer.Node node2 = loadBalancer.selectNode(context);
        LoadBalancer.Node node3 = loadBalancer.selectNode(context);
        LoadBalancer.Node node4 = loadBalancer.selectNode(context);
        
        assertNotNull(node1);
        assertNotNull(node2);
        assertNotNull(node3);
        assertNotNull(node4);
        
        // 验证轮询顺序（可能因为并发原因不完全按顺序）
        assertNotEquals(node1.getId(), node2.getId());
    }
    
    @Test
    void testRandomStrategy() {
        when(properties.getStrategy()).thenReturn(LoadBalancerProperties.Strategy.RANDOM);
        
        LoadBalancer.LoadBalancerContext context = createTestContext("client1");
        
        // 测试随机选择
        LoadBalancer.Node node1 = loadBalancer.selectNode(context);
        LoadBalancer.Node node2 = loadBalancer.selectNode(context);
        
        assertNotNull(node1);
        assertNotNull(node2);
        
        // 随机策略可能选择相同节点，这里只验证能正常选择
        assertTrue(Arrays.asList("node1", "node2", "node3").contains(node1.getId()));
        assertTrue(Arrays.asList("node1", "node2", "node3").contains(node2.getId()));
    }
    
    @Test
    void testLeastConnectionsStrategy() {
        when(properties.getStrategy()).thenReturn(LoadBalancerProperties.Strategy.LEAST_CONNECTIONS);
        
        LoadBalancer.LoadBalancerContext context = createTestContext("client1");
        
        // 模拟不同连接数
        loadBalancer.updateConnectionCount("node1", 5);
        loadBalancer.updateConnectionCount("node2", 3);
        loadBalancer.updateConnectionCount("node3", 1);
        
        // 应该选择连接数最少的节点
        LoadBalancer.Node selectedNode = loadBalancer.selectNode(context);
        assertNotNull(selectedNode);
        assertEquals("node3", selectedNode.getId());
    }
    
    @Test
    void testWeightedRoundRobinStrategy() {
        when(properties.getStrategy()).thenReturn(LoadBalancerProperties.Strategy.WEIGHTED_ROUND_ROBIN);
        
        LoadBalancer.LoadBalancerContext context = createTestContext("client1");
        
        // 测试加权轮询
        Map<String, Integer> nodeCounts = new ConcurrentHashMap<>();
        
        // 执行多次选择，统计各节点被选中的次数
        for (int i = 0; i < 100; i++) {
            LoadBalancer.Node node = loadBalancer.selectNode(context);
            assertNotNull(node);
            nodeCounts.merge(node.getId(), 1, Integer::sum);
        }
        
        // 验证加权效果（node2权重为2，应该被选中更多次）
        assertTrue(nodeCounts.get("node2") > nodeCounts.get("node1"));
        assertTrue(nodeCounts.get("node2") > nodeCounts.get("node3"));
    }
    
    @Test
    void testNodeAvailability() {
        LoadBalancer.LoadBalancerContext context = createTestContext("client1");
        
        // 设置节点不可用
        loadBalancer.updateNodeStatus("node1", false);
        loadBalancer.updateNodeStatus("node2", false);
        
        // 应该只能选择node3
        LoadBalancer.Node selectedNode = loadBalancer.selectNode(context);
        assertNotNull(selectedNode);
        assertEquals("node3", selectedNode.getId());
        
        // 所有节点都不可用时应该返回null
        loadBalancer.updateNodeStatus("node3", false);
        selectedNode = loadBalancer.selectNode(context);
        assertNull(selectedNode);
    }
    
    @Test
    void testTagFiltering() {
        LoadBalancer.LoadBalancerContext context = createContextWithTags("client1", Arrays.asList("tag1"));
        
        // 只有node1和node2有tag1标签
        LoadBalancer.Node selectedNode = loadBalancer.selectNode(context);
        assertNotNull(selectedNode);
        assertTrue(Arrays.asList("node1", "node2").contains(selectedNode.getId()));
    }
    
    @Test
    void testStatistics() {
        LoadBalancer.LoadBalancerContext context = createTestContext("client1");
        
        // 执行一些选择操作
        for (int i = 0; i < 10; i++) {
            loadBalancer.selectNode(context);
        }
        
        // 记录一些成功和失败
        loadBalancer.recordSuccess("node1");
        loadBalancer.recordSuccess("node2");
        loadBalancer.recordFailure("node3");
        
        LoadBalancer.LoadBalancerStats stats = loadBalancer.getStats();
        
        assertEquals(10, stats.getTotalRequests());
        assertEquals(2, stats.getSuccessfulRequests());
        assertEquals(1, stats.getFailedRequests());
        assertEquals(3, stats.getTotalNodes());
    }
    
    @Test
    void testLoadBalancerDisabled() {
        when(properties.isEnabled()).thenReturn(false);
        
        LoadBalancer.LoadBalancerContext context = createTestContext("client1");
        LoadBalancer.Node selectedNode = loadBalancer.selectNode(context);
        
        assertNull(selectedNode);
    }
    
    /**
     * 添加测试节点
     */
    private void addTestNodes() {
        DefaultLoadBalancer.LoadBalancerNode node1 = new DefaultLoadBalancer.LoadBalancerNode(
                "node1", "localhost", 8081, 1, 100, Arrays.asList("tag1", "tag2"));
        DefaultLoadBalancer.LoadBalancerNode node2 = new DefaultLoadBalancer.LoadBalancerNode(
                "node2", "localhost", 8082, 2, 100, Arrays.asList("tag1"));
        DefaultLoadBalancer.LoadBalancerNode node3 = new DefaultLoadBalancer.LoadBalancerNode(
                "node3", "localhost", 8083, 1, 100, Arrays.asList("tag3"));
        
        loadBalancer.addNode(node1);
        loadBalancer.addNode(node2);
        loadBalancer.addNode(node3);
    }
    
    /**
     * 创建测试上下文
     */
    private LoadBalancer.LoadBalancerContext createTestContext(String clientId) {
        return new LoadBalancer.LoadBalancerContext() {
            @Override
            public String getClientIp() {
                return "127.0.0.1";
            }
            
            @Override
            public String getClientId() {
                return clientId;
            }
            
            @Override
            public String getRequestType() {
                return "test";
            }
            
            @Override
            public Object getRequestData() {
                return null;
            }
            
            @Override
            public String getSessionId() {
                return "session1";
            }
            
            @Override
            public String getUserId() {
                return "user1";
            }
            
            @Override
            public List<String> getRequiredTags() {
                return null;
            }
        };
    }
    
    /**
     * 创建带标签的测试上下文
     */
    private LoadBalancer.LoadBalancerContext createContextWithTags(String clientId, List<String> requiredTags) {
        return new LoadBalancer.LoadBalancerContext() {
            @Override
            public String getClientIp() {
                return "127.0.0.1";
            }
            
            @Override
            public String getClientId() {
                return clientId;
            }
            
            @Override
            public String getRequestType() {
                return "test";
            }
            
            @Override
            public Object getRequestData() {
                return null;
            }
            
            @Override
            public String getSessionId() {
                return "session1";
            }
            
            @Override
            public String getUserId() {
                return "user1";
            }
            
            @Override
            public List<String> getRequiredTags() {
                return requiredTags;
            }
        };
    }
} 