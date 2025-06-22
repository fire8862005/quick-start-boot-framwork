package org.dw.netty.management;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.netty.channel.Channel;
import io.netty.channel.ChannelId;
import io.netty.channel.embedded.EmbeddedChannel;

/**
 * ConnectionIdManager 测试
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description ConnectionIdManagerTest
 */
class ConnectionIdManagerTest {

    private ConnectionIdManager connectionIdManager;
    private Channel channel;
    private ChannelId channelId;
    private String connectionId;

    @BeforeEach
    void setUp() {
        connectionIdManager = new ConnectionIdManager();
        channel = new EmbeddedChannel();
        channelId = channel.id();
        connectionId = "test_user_123";
    }

    @Test
    void testRegisterAndRemoveConnectionId() {
        // 注册连接标识符
        connectionIdManager.registerConnectionId(channel, connectionId);
        
        // 验证注册成功
        assertEquals(connectionId, connectionIdManager.getConnectionId(channelId));
        assertEquals(channelId, connectionIdManager.getChannelId(connectionId));
        assertTrue(connectionIdManager.hasConnectionId(connectionId));
        assertTrue(connectionIdManager.hasChannelId(channelId));
        
        // 通过 ChannelId 移除
        connectionIdManager.removeConnectionId(channelId);
        
        // 验证移除成功
        assertNull(connectionIdManager.getConnectionId(channelId));
        assertNull(connectionIdManager.getChannelId(connectionId));
        assertFalse(connectionIdManager.hasConnectionId(connectionId));
        assertFalse(connectionIdManager.hasChannelId(channelId));
    }

    @Test
    void testRemoveConnectionIdByChannelId() {
        // 注册连接标识符
        connectionIdManager.registerConnectionId(channel, connectionId);
        
        // 通过 ChannelId 移除
        connectionIdManager.removeConnectionId(channelId);
        
        // 验证移除成功
        assertNull(connectionIdManager.getConnectionId(channelId));
        assertNull(connectionIdManager.getChannelId(connectionId));
    }

    @Test
    void testRemoveConnectionIdByString() {
        // 注册连接标识符
        connectionIdManager.registerConnectionId(channel, connectionId);
        
        // 通过业务标识符移除
        connectionIdManager.removeConnectionId(connectionId);
        
        // 验证移除成功
        assertNull(connectionIdManager.getConnectionId(channelId));
        assertNull(connectionIdManager.getChannelId(connectionId));
    }

    @Test
    void testRemoveNonExistentConnectionId() {
        // 移除不存在的连接标识符（不应该抛出异常）
        assertDoesNotThrow(() -> {
            connectionIdManager.removeConnectionId(channelId);
            connectionIdManager.removeConnectionId("non_existent_id");
        });
    }

    @Test
    void testRemoveConnectionIdWithNullChannelId() {
        // 移除 null ChannelId（不应该抛出异常）
        assertDoesNotThrow(() -> {
            connectionIdManager.removeConnectionId((ChannelId) null);
        });
    }

    @Test
    void testRemoveConnectionIdWithNullString() {
        // 移除 null 业务标识符（不应该抛出异常）
        assertDoesNotThrow(() -> {
            connectionIdManager.removeConnectionId((String) null);
        });
    }

    @Test
    void testStatisticsAfterRemove() {
        // 注册多个连接标识符
        connectionIdManager.registerConnectionId(channel, connectionId);
        
        Channel channel2 = new EmbeddedChannel();
        String connectionId2 = "test_user_456";
        connectionIdManager.registerConnectionId(channel2, connectionId2);
        
        // 验证统计信息
        var stats = connectionIdManager.getStatistics();
        assertEquals(2, stats.get("totalConnections"));
        
        // 移除一个连接标识符
        connectionIdManager.removeConnectionId(channelId);
        
        // 验证统计信息更新
        stats = connectionIdManager.getStatistics();
        assertEquals(1, stats.get("totalConnections"));
    }
} 