package org.dw.netty.handler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.dw.netty.message.AbstractMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * AbstractMessageHandler 测试
 * 
 * @author praying
 * @date 2024/3/18 23:45
 * @description AbstractMessageHandlerTest
 */
@ExtendWith(MockitoExtension.class)
class AbstractMessageHandlerTest {
    
    private TestMessageHandler handler;
    private TestMessage message;
    
    @BeforeEach
    void setUp() {
        handler = new TestMessageHandler();
        message = new TestMessage();
    }
    
    @Test
    void testNormalMessageHandling() {
        // 正常消息处理
        assertDoesNotThrow(() -> handler.handle(message));
        
        // 验证处理流程
        assertTrue(handler.isBeforeHandleCalled());
        assertTrue(handler.isDoHandleCalled());
        assertTrue(handler.isAfterHandleCalled());
        assertFalse(handler.isOnHandleErrorCalled());
    }
    
    @Test
    void testBusinessExceptionHandling() {
        // 设置业务异常
        handler.setThrowBusinessException(true);
        
        // 业务异常不应该重新抛出
        assertDoesNotThrow(() -> handler.handle(message));
        
        // 验证处理流程
        assertTrue(handler.isBeforeHandleCalled());
        assertTrue(handler.isDoHandleCalled());
        assertFalse(handler.isAfterHandleCalled()); // 异常后不执行后置处理
        assertTrue(handler.isOnHandleErrorCalled());
        
        // 验证异常类型
        assertTrue(handler.getLastException() instanceof AbstractMessageHandler.BusinessException);
    }
    
    @Test
    void testSystemExceptionHandling() {
        // 设置系统异常
        handler.setThrowSystemException(true);
        
        // 系统异常应该重新抛出
        Exception exception = assertThrows(RuntimeException.class, () -> handler.handle(message));
        assertEquals("系统异常", exception.getMessage());
        
        // 验证处理流程
        assertTrue(handler.isBeforeHandleCalled());
        assertTrue(handler.isDoHandleCalled());
        assertFalse(handler.isAfterHandleCalled()); // 异常后不执行后置处理
        assertTrue(handler.isOnHandleErrorCalled());
        
        // 验证异常类型
        assertTrue(handler.getLastException() instanceof RuntimeException);
    }
    
    @Test
    void testBeforeHandleException() {
        // 设置前置处理异常
        handler.setThrowBeforeHandleException(true);
        
        // 前置处理异常应该重新抛出
        Exception exception = assertThrows(RuntimeException.class, () -> handler.handle(message));
        assertEquals("前置处理异常", exception.getMessage());
        
        // 验证处理流程
        assertTrue(handler.isBeforeHandleCalled());
        assertFalse(handler.isDoHandleCalled()); // 前置异常后不执行核心处理
        assertFalse(handler.isAfterHandleCalled());
        assertTrue(handler.isOnHandleErrorCalled());
    }
    
    @Test
    void testAfterHandleException() {
        // 设置后置处理异常
        handler.setThrowAfterHandleException(true);
        
        // 后置处理异常应该重新抛出
        Exception exception = assertThrows(RuntimeException.class, () -> handler.handle(message));
        assertEquals("后置处理异常", exception.getMessage());
        
        // 验证处理流程
        assertTrue(handler.isBeforeHandleCalled());
        assertTrue(handler.isDoHandleCalled());
        assertTrue(handler.isAfterHandleCalled());
        assertTrue(handler.isOnHandleErrorCalled());
    }
    
    @Test
    void testBusinessExceptionInheritance() {
        // 测试业务异常继承
        AbstractMessageHandler.BusinessException businessException = 
            new AbstractMessageHandler.BusinessException("业务异常");
        
        assertTrue(businessException instanceof RuntimeException);
        assertEquals("业务异常", businessException.getMessage());
    }
    
    @Test
    void testBusinessExceptionWithCause() {
        // 测试带原因的业务异常
        RuntimeException cause = new RuntimeException("原因");
        AbstractMessageHandler.BusinessException businessException = 
            new AbstractMessageHandler.BusinessException("业务异常", cause);
        
        assertEquals("业务异常", businessException.getMessage());
        assertEquals(cause, businessException.getCause());
    }
    
    // 测试消息类
    static class TestMessage extends AbstractMessage {
        private String content = "test";
        
        public String getContent() {
            return content;
        }
        
        public void setContent(String content) {
            this.content = content;
        }
    }
    
    // 测试处理器类
    static class TestMessageHandler extends AbstractMessageHandler<TestMessage> {
        
        private boolean beforeHandleCalled = false;
        private boolean doHandleCalled = false;
        private boolean afterHandleCalled = false;
        private boolean onHandleErrorCalled = false;
        private Exception lastException = null;
        
        private boolean throwBusinessException = false;
        private boolean throwSystemException = false;
        private boolean throwBeforeHandleException = false;
        private boolean throwAfterHandleException = false;
        
        @Override
        protected void beforeHandle(TestMessage message) {
            beforeHandleCalled = true;
            if (throwBeforeHandleException) {
                throw new RuntimeException("前置处理异常");
            }
        }
        
        @Override
        protected void doHandle(TestMessage message) {
            doHandleCalled = true;
            if (throwBusinessException) {
                throw new BusinessException("业务异常");
            }
            if (throwSystemException) {
                throw new RuntimeException("系统异常");
            }
        }
        
        @Override
        protected void afterHandle(TestMessage message) {
            afterHandleCalled = true;
            if (throwAfterHandleException) {
                throw new RuntimeException("后置处理异常");
            }
        }
        
        @Override
        protected void onHandleError(TestMessage message, Exception exception) {
            onHandleErrorCalled = true;
            lastException = exception;
        }
        
        // Getters and setters
        public boolean isBeforeHandleCalled() {
            return beforeHandleCalled;
        }
        
        public boolean isDoHandleCalled() {
            return doHandleCalled;
        }
        
        public boolean isAfterHandleCalled() {
            return afterHandleCalled;
        }
        
        public boolean isOnHandleErrorCalled() {
            return onHandleErrorCalled;
        }
        
        public Exception getLastException() {
            return lastException;
        }
        
        public void setThrowBusinessException(boolean throwBusinessException) {
            this.throwBusinessException = throwBusinessException;
        }
        
        public void setThrowSystemException(boolean throwSystemException) {
            this.throwSystemException = throwSystemException;
        }
        
        public void setThrowBeforeHandleException(boolean throwBeforeHandleException) {
            this.throwBeforeHandleException = throwBeforeHandleException;
        }
        
        public void setThrowAfterHandleException(boolean throwAfterHandleException) {
            this.throwAfterHandleException = throwAfterHandleException;
        }
        
        public void reset() {
            beforeHandleCalled = false;
            doHandleCalled = false;
            afterHandleCalled = false;
            onHandleErrorCalled = false;
            lastException = null;
            throwBusinessException = false;
            throwSystemException = false;
            throwBeforeHandleException = false;
            throwAfterHandleException = false;
        }
    }
} 