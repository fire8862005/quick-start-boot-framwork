package org.dw.reliablemessage.api.port;

/**
 * 分布式执行锁端口。
 */
public interface DistributedExecutionLock {

    /**
     * 尝试获取锁。
     *
     * @param lockName 锁名称
     * @param waitMillis 等待时间
     * @param leaseMillis 租约时间
     * @return 是否获取成功
     */
    boolean tryLock(String lockName, long waitMillis, long leaseMillis);

    /**
     * 为当前线程已持有的锁续租。
     *
     * @param lockName 锁名称
     * @param leaseMillis 新租约时间
     * @return true 表示续租成功，false 表示当前线程已不再持有该锁
     */
    default boolean renewLock(String lockName, long leaseMillis) {
        throw new UnsupportedOperationException("当前 DistributedExecutionLock 未实现 renewLock");
    }

    /**
     * 释放锁。
     *
     * @param lockName 锁名称
     */
    void unlock(String lockName);
}
