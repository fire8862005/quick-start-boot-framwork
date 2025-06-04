package quick.start.boot.core.lock;

import java.util.function.Supplier;

import quick.start.boot.core.lock.exception.UnableToAcquireLockException;

/**
 * <p>DistributedLock .
 *
 * <p>change history:
 *
 * <pre>
 * date         defect       person          comments
 * --------------------------------------------------------------------------------
 * 2025/5/31    ********     Wei Ding    create file.
 * </pre>
 *
 * @author Wei Ding
 * @date 2025/5/31 15:10
 * @copyright 2025, FA Software (Shanghai) Co., Ltd. All Rights Reserved.
 * @since 1.0.0
 */
/**
 * 分布式锁接口，用于封装分布式锁的操作。
 */
public interface DistributedLock {

    /**
     * 尝试获取锁并执行目标方法。
     *
     * @param resourceName   锁的名称
     * @param waitTimeMillis 等待时间，毫秒（超时放弃获锁，抛出UnableToAcquireLockException）
     * @param leaseTimeMillis 持锁时间，毫秒（超时自动释放）
     * @param targetMethod 目标方法
     * @return 目标方法执行结果
     * @throws UnableToAcquireLockException 如果无法获取锁则抛出此异常
     */
    <T> T tryLock(String resourceName, long waitTimeMillis, long leaseTimeMillis, Supplier<T> targetMethod) throws UnableToAcquireLockException;

    /**
     * 尝试获取锁并执行目标方法。
     *
     * @param resourceName   锁的名称
     * @param waitTimeMillis 等待时间，毫秒（超时放弃获锁，抛出UnableToAcquireLockException）
     * @param leaseTimeMillis 持锁时间，毫秒（超时自动释放）
     * @param targetMethod 目标方法
     * @throws UnableToAcquireLockException 如果无法获取锁则抛出此异常
     */
    void tryLock(String resourceName, long waitTimeMillis, long leaseTimeMillis, Runnable targetMethod) throws UnableToAcquireLockException;

    /**
     * 获取锁并执行目标方法。
     *
     * @param resourceName   锁的名称
     * @param leaseTimeMillis 持锁时间，毫秒（超时自动释放）
     * @param targetMethod 目标方法
     * @return 目标方法执行结果
     */
    <T> T lock(String resourceName, long leaseTimeMillis, Supplier<T> targetMethod);

    /**
     * 获取锁并执行目标方法。
     *
     * @param resourceName   锁的名称
     * @param leaseTimeMillis 持锁时间，毫秒（超时自动释放）
     * @param targetMethod 目标方法
     */
    void lock(String resourceName, long leaseTimeMillis, Runnable targetMethod);
}
