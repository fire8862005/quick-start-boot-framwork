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
     * 释放锁。
     *
     * @param lockName 锁名称
     */
    void unlock(String lockName);
}
