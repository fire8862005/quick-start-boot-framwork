package quick.start.boot.upload;

import java.io.IOException;
import java.nio.file.Path;

/** 两种上传实现共用的容量协调契约；任务状态仍由各自任务仓负责。 */
public interface UploadCapacity {

    static UploadCapacity forWorkspace(Path root, UploadResourceLimits limits) {
        return new FileUploadCapacity(root, limits);
    }

    <T> T admit(String scope, String uploadId, long reservedBytes, UsageReader reader, Operation<T> operation)
            throws IOException;

    Lease publish() throws IOException;

    record Usage(boolean existing, long activeTasks, long reservedBytes) {
    }

    @FunctionalInterface
    interface UsageReader {

        Usage read(String scope, String uploadId) throws IOException;

    }

    @FunctionalInterface
    interface Operation<T> {

        T run() throws IOException;

    }

    @FunctionalInterface
    interface Lease extends AutoCloseable {

        @Override
        void close() throws IOException;

    }

}
