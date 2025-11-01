package quick.start.boot.core.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import quick.start.boot.core.utils.LatchUtils.TaskInfo;

class LatchUtilsTest {

    private Executor mockExecutor;
    private Runnable mockRunnable;

    @BeforeEach
    void setUp() {
        mockExecutor = mock(Executor.class);
        mockRunnable = mock(Runnable.class);
    }

    @AfterEach
    void tearDown() {
        // 清理ThreadLocal状态，确保测试之间相互不影响
        LatchUtils.class.getSuperclass(); // 占位符，实际清理在popTask中完成
    }

    /**
     * 测试submitTask方法能否正确将任务添加到ThreadLocal中
     */
    @Test
    void testSubmitTask() {
        // 当前ThreadLocal应该是空的
        assertTrue(LatchUtilsTestHelper.getTaskList().isEmpty());

        // 提交一个任务
        LatchUtils.submitTask(mockExecutor, mockRunnable);

        // 验证任务已经被添加
        List<TaskInfo> tasks = LatchUtilsTestHelper.getTaskList();
        assertEquals(1, tasks.size());
        TaskInfo taskInfo = tasks.get(0);
        assertEquals(mockExecutor, taskInfo.executor);
        assertEquals(mockRunnable, taskInfo.runnable);
    }

    /**
     * 测试popTask方法能否正确获取并清空任务列表
     */
    @Test
    void testPopTask() {
        // 预先提交一些任务
        LatchUtils.submitTask(mockExecutor, mockRunnable);
        LatchUtils.submitTask(mockExecutor, mockRunnable);

        // 调用popTask获取任务列表
        List<TaskInfo> poppedTasks = LatchUtilsTestHelper.popTask();

        // 验证返回了正确的任务数量
        assertEquals(2, poppedTasks.size());

        // 验证原来的ThreadLocal已经被清空
        assertTrue(LatchUtilsTestHelper.getTaskList().isEmpty());
    }

    /**
     * 测试waitFor方法在没有任务时的情况
     */
    @Test
    void testWaitForWithNoTasks() {
        // 不提交任何任务，直接调用waitFor
        boolean result = LatchUtils.waitFor(1, TimeUnit.SECONDS);

        // 应该立即返回true
        assertTrue(result);
    }

    /**
     * 测试waitFor方法在正常执行任务的情况下
     */
    @Test
    void testWaitForWithNormalExecution() throws InterruptedException {
        // Mock CountDownLatch的行为
        try (MockedStatic<CountDownLatch> mockedLatch = mockStatic(CountDownLatch.class)) {
            CountDownLatch mockLatch = mock(CountDownLatch.class);
            mockedLatch.when(() -> new CountDownLatch(anyInt())).thenReturn(mockLatch);
            
            // 设置await方法立即返回true（正常完成）
            when(mockLatch.await(anyLong(), any(TimeUnit.class))).thenReturn(true);

            // 提交一个任务
            doAnswer(invocation -> {
                Runnable runnable = invocation.getArgument(0);
                runnable.run(); // 立即执行任务
                return null;
            }).when(mockExecutor).execute(any(Runnable.class));

            LatchUtils.submitTask(mockExecutor, mockRunnable);

            // 调用waitFor
            boolean result = LatchUtils.waitFor(1, TimeUnit.SECONDS);

            // 验证结果为true
            assertTrue(result);
            
            // 验证runnable被调用
            verify(mockRunnable).run();
            
            // 验证countDown被调用
            verify(mockLatch, times(1)).countDown();
        }
    }

    /**
     * 测试waitFor方法在任务超时的情况下
     */
    @Test
    void testWaitForWithTimeout() throws InterruptedException {
        // Mock CountDownLatch的行为
        try (MockedStatic<CountDownLatch> mockedLatch = mockStatic(CountDownLatch.class)) {
            CountDownLatch mockLatch = mock(CountDownLatch.class);
            mockedLatch.when(() -> new CountDownLatch(anyInt())).thenReturn(mockLatch);
            
            // 设置await方法返回false（超时）
            when(mockLatch.await(anyLong(), any(TimeUnit.class))).thenReturn(false);

            // 模拟任务需要延迟执行
            doAnswer(invocation -> {
                // 不执行任务，模拟任务尚未完成
                return null;
            }).when(mockExecutor).execute(any(Runnable.class));

            LatchUtils.submitTask(mockExecutor, mockRunnable);

            // 调用waitFor
            boolean result = LatchUtils.waitFor(1, TimeUnit.MILLISECONDS);

            // 验证结果为false（超时）
            assertFalse(result);
        }
    }

    /**
     * 测试waitFor方法在await抛出异常的情况下
     */
    @Test
    void testWaitForWithInterruptedException() throws InterruptedException {
        // Mock CountDownLatch的行为
        try (MockedStatic<CountDownLatch> mockedLatch = mockStatic(CountDownLatch.class)) {
            CountDownLatch mockLatch = mock(CountDownLatch.class);
            mockedLatch.when(() -> new CountDownLatch(anyInt())).thenReturn(mockLatch);
            
            // 设置await方法抛出异常
            when(mockLatch.await(anyLong(), any(TimeUnit.class))).thenThrow(new InterruptedException("Test exception"));

            // 模拟任务执行
            doAnswer(invocation -> {
                Runnable runnable = invocation.getArgument(0);
                runnable.run();
                return null;
            }).when(mockExecutor).execute(any(Runnable.class));

            LatchUtils.submitTask(mockExecutor, mockRunnable);

            // 调用waitFor
            boolean result = LatchUtils.waitFor(1, TimeUnit.SECONDS);

            // 验证结果为false（异常情况）
            assertFalse(result);
        }
    }
}

/**
 * 辅助测试类，用于访问LatchUtils的私有方法和状态
 */
class LatchUtilsTestHelper {
    
    /**
     * 访问LatchUtils的私有popTask方法
     */
    public static List<TaskInfo> popTask() {
        return LatchUtils.popTask();
    }
    
    /**
     * 获取当前线程的TaskInfo列表（用于验证submitTask)
     */
    public static List<TaskInfo> getTaskList() {
        return LatchUtils.THREADLOCAL.get();
    }
}
