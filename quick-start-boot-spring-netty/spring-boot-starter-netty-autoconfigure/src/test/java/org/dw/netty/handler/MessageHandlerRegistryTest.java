package org.dw.netty.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.dw.netty.message.AbstractMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * MessageHandlerRegistry 测试类
 * 
 * @author praying
 * @date 2024/3/18 23:30
 * @description MessageHandlerRegistryTest
 */
@SpringBootTest
class MessageHandlerRegistryTest {

    @Autowired
    private MessageHandlerRegistry messageHandlerRegistry;

    // 测试用的消息类
    public static class TestMessage extends AbstractMessage {
        private String content;

        public TestMessage() {
            super();
        }

        public TestMessage(String content) {
            super();
            this.content = content;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }
    }

    // 测试用的处理器
    public static class TestMessageHandler extends AbstractMessageHandler<TestMessage> {
        private boolean handled = false;
        private TestMessage lastMessage = null;

        @Override
        protected void doHandle(TestMessage message) {
            this.handled = true;
            this.lastMessage = message;
        }

        public boolean isHandled() {
            return handled;
        }

        public TestMessage getLastMessage() {
            return lastMessage;
        }

        public void reset() {
            this.handled = false;
            this.lastMessage = null;
        }
    }

    @Test
    void testMessageHandlerRegistration() {
        // 验证处理器注册
        assertTrue(messageHandlerRegistry.hasHandler(TestMessage.class));
        assertEquals(1, messageHandlerRegistry.getHandlerCount());
    }

    @Test
    void testMessageHandling() {
        // 创建测试消息
        TestMessage testMessage = new TestMessage("Hello World");
        
        // 处理消息
        messageHandlerRegistry.handleMessage(testMessage);
        
        // 验证消息被正确处理
        assertNotNull(testMessage.getMessageId());
        assertNotNull(testMessage.getMessageType());
        assertTrue(testMessage.getTimestamp() > 0);
    }

    @Test
    void testGetHandler() {
        // 获取处理器
        MessageHandler<TestMessage> handler = messageHandlerRegistry.getHandler(TestMessage.class);
        assertNotNull(handler);
        assertEquals(TestMessage.class, handler.getMessageType());
    }

    @Test
    void testRegisteredMessageTypes() {
        // 验证注册的消息类型
        var messageTypes = messageHandlerRegistry.getRegisteredMessageTypes();
        assertTrue(messageTypes.contains(TestMessage.class));
    }
} 