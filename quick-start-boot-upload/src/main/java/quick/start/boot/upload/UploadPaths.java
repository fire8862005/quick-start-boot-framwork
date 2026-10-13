package quick.start.boot.upload;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** 持久化布局集中维护，属于存储格式，不是业务可调参数。 */
final class UploadPaths {

    static final String METADATA = "task.properties";
    static final String METADATA_TEMP = "task.tmp";
    static final String COMPLETED_METADATA = "completed.properties";
    static final String COMPLETED_METADATA_TEMP = "completed.tmp";
    static final String LOCK = "task.lock";
    static final String CHUNK_TEMP = "chunk.tmp";
    static final String MERGING = "content.merging";
    static final String CONTENT = "content.bin";
    static final String PART_SUFFIX = ".part";
    static final String ID_PATTERN = "[0-9a-f]{64}";

    private UploadPaths() {
    }

    static Path safe(Path root, Path path) throws IOException {
        if (!path.startsWith(root)) {
            throw new IOException("Storage path escapes root");
        }
        for (Path current = path; current != null; current = current.getParent()) {
            if (Files.isSymbolicLink(current)) {
                throw new IOException("Symbolic links are not allowed in upload storage");
            }
        }
        return path;
    }

    static void publish(Path source, Path target) throws IOException {
        // 不支持原子移动时明确失败，避免半成品可见。
        Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

}
