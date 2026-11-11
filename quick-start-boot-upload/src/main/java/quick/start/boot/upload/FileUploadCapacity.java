package quick.start.boot.upload;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.locks.ReentrantLock;

/** 只锁创建任务及发布槽位；额度从任务快照重建，不另维护易失计数器。 */
final class FileUploadCapacity implements UploadCapacity {

    private static final ReentrantLock[] LOCKS = locks();

    private final Path root;

    private final UploadResourceLimits limits;

    FileUploadCapacity(Path root, UploadResourceLimits limits) {
        this.root = root.toAbsolutePath().normalize();
        this.limits = java.util.Objects.requireNonNull(limits, "limits");
    }

    @Override
    public <T> T admit(String scope, String uploadId, long reservedBytes, UsageReader reader, Operation<T> operation)
            throws IOException {
        if (limits.maxActiveTasksPerScope() == 0 && limits.maxStagingBytes() == 0) {
            return operation.run();
        }
        Lease lease = acquire("admission.lock");
        if (lease == null) {
            throw new UploadLimitExceededException(UploadLimitExceededException.Limit.ADMISSION_BUSY);
        }
        try (lease) {
            Usage usage = reader.read(scope, uploadId);
            if (!usage.existing()) {
                limits.check(usage.activeTasks(), usage.reservedBytes(), reservedBytes);
            }
            return operation.run();
        }
    }

    @Override
    public Lease publish() throws IOException {
        if (limits.maxConcurrentPublishes() == 0) {
            return () -> {
            };
        }
        for (int slot = 0; slot < limits.maxConcurrentPublishes(); slot++) {
            Lease lease = acquire("publish-" + slot + ".lock");
            if (lease != null) {
                return lease;
            }
        }
        throw new UploadLimitExceededException(UploadLimitExceededException.Limit.CONCURRENT_PUBLISHES);
    }

    private Lease acquire(String name) throws IOException {
        Path directory = UploadPaths.safe(root, root.resolve(".capacity"));
        Files.createDirectories(directory);
        Path file = UploadPaths.safe(root, directory.resolve(name));
        ReentrantLock local = LOCKS[Math.floorMod(file.hashCode(), LOCKS.length)];
        if (!local.tryLock()) {
            return null;
        }
        FileChannel channel = null;
        try {
            channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock lock = channel.tryLock();
            if (lock != null) {
                return lease(channel, lock, local);
            }
        }
        catch (OverlappingFileLockException busy) {
            // 其他同 JVM 实例或类加载器持有同一个工作目录的锁。
        }
        catch (IOException | RuntimeException failure) {
            close(channel, local);
            throw failure;
        }
        close(channel, local);
        return null;
    }

    private Lease lease(FileChannel channel, FileLock lock, ReentrantLock local) {
        return () -> {
            try (channel; lock) {
                // 先释放文件锁，再关闭句柄；永久保留锁文件。
            }
            finally {
                local.unlock();
            }
        };
    }

    private void close(FileChannel channel, ReentrantLock local) throws IOException {
        try {
            if (channel != null) {
                channel.close();
            }
        }
        finally {
            local.unlock();
        }
    }

    private static ReentrantLock[] locks() {
        var locks = new ReentrantLock[256];
        for (int i = 0; i < locks.length; i++) {
            locks[i] = new ReentrantLock();
        }
        return locks;
    }

}
