package org.dw.reliablemessage.lock.redisson;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.dw.reliablemessage.api.port.DistributedExecutionLock;
import org.redisson.api.RExpirable;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

/**
 * Redisson 分布式执行锁实现。
 */
public class RedissonDistributedExecutionLock implements DistributedExecutionLock {

    private final RedissonClient redissonClient;

    public RedissonDistributedExecutionLock(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    @Override
    public boolean tryLock(String lockName, long waitMillis, long leaseMillis) {
        try {
            RLock lock = redissonClient.getLock(lockName);
            return lock.tryLock(waitMillis, leaseMillis, TimeUnit.MILLISECONDS);
        }
        catch (InterruptedException interruptedException) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public boolean renewLock(String lockName, long leaseMillis) {
        RLock lock = redissonClient.getLock(lockName);
        if (!lock.isHeldByCurrentThread()) {
            return false;
        }
        if (!(lock instanceof RExpirable expirable)) {
            throw new IllegalStateException("当前 Redisson 锁实现不支持 TTL 续租: " + lock.getClass().getName());
        }
        return expirable.expire(Duration.ofMillis(leaseMillis));
    }

    @Override
    public void unlock(String lockName) {
        RLock lock = redissonClient.getLock(lockName);
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }

}
