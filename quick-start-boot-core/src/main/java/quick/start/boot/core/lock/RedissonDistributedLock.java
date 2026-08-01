package quick.start.boot.core.lock;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import quick.start.boot.core.exception.UnableToAcquireLockException;

public class RedissonDistributedLock implements DistributedLock {

    private final RedissonClient redissonClient;

    public RedissonDistributedLock(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    @Override
    public <T> T tryLock(String resourceName, long waitTimeMillis, long leaseTimeMillis, Supplier<T> targetMethod)
            throws UnableToAcquireLockException {
        RLock lock = redissonClient.getLock(resourceName);
        try {
            if (!lock.tryLock(waitTimeMillis, leaseTimeMillis, TimeUnit.MILLISECONDS)) {
                throw new UnableToAcquireLockException("Unable to acquire lock for resource: " + resourceName);
            }
            return targetMethod.get();
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UnableToAcquireLockException("Interrupted while waiting for lock", e);
        }
        finally {
            if (lock.isLocked() && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public void tryLock(String resourceName, long waitTimeMillis, long leaseTimeMillis, Runnable targetMethod)
            throws UnableToAcquireLockException {
        RLock lock = redissonClient.getLock(resourceName);
        try {
            if (!lock.tryLock(waitTimeMillis, leaseTimeMillis, TimeUnit.MILLISECONDS)) {
                throw new UnableToAcquireLockException("Unable to acquire lock for resource: " + resourceName);
            }
            targetMethod.run();
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UnableToAcquireLockException("Interrupted while waiting for lock", e);
        }
        finally {
            if (lock.isLocked() && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public <T> T lock(String resourceName, long leaseTimeMillis, Supplier<T> targetMethod) {
        RLock lock = redissonClient.getLock(resourceName);
        try {
            lock.lock(leaseTimeMillis, TimeUnit.MILLISECONDS);
            return targetMethod.get();
        }
        finally {
            if (lock.isLocked() && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    @Override
    public void lock(String resourceName, long leaseTimeMillis, Runnable targetMethod) {
        RLock lock = redissonClient.getLock(resourceName);
        try {
            lock.lock(leaseTimeMillis, TimeUnit.MILLISECONDS);
            targetMethod.run();
        }
        finally {
            if (lock.isLocked() && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

}