package quick.start.boot.upload.s3;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import quick.start.boot.upload.UploadHashes;
import quick.start.boot.upload.UploadContentTypes;
import quick.start.boot.upload.FileMetadata;
import quick.start.boot.upload.StoredFile;
import quick.start.boot.upload.UploadCapacity;
import quick.start.boot.upload.UploadResourceLimits;
import quick.start.boot.upload.UploadScopePolicy;
import quick.start.boot.upload.UploadTaskDiscovery;

/** 只持久化直传控制信息；锁文件保留，避免不同进程锁住不同 inode。 */
final class DirectUploadRepository {

    static final String WORKSPACE_DIRECTORY = "direct-tasks";

    private static final int LOCK_STRIPE_COUNT = 256;

    private static final String UPLOAD_ID_PATTERN = "[0-9a-f]{32}";

    private static final String LOCK_FILE = "task.lock";

    private static final String METADATA_FILE = "task.properties";

    private static final String METADATA_TEMP_FILE = "task.tmp";

    private static final String REMOTE_ID = "remoteId";

    private static final String BUCKET = "bucket";

    private static final String OBJECT_KEY = "key";

    private static final String FILE_SIZE = "size";

    private static final String PART_SIZE = "partSize";

    private static final String LAST_TOUCHED = "touched";

    private static final String COMPLETED = "completed";

    private static final String CHECKSUM_ALGORITHM = "checksumAlgorithm";

    private static final String CONTENT_TYPE = "contentType";

    private static final String FILE_NAME = "fileName";

    private static final String ETAG = "eTag";

    private static final String LAST_MODIFIED = "lastModified";

    private static final String VERSION_ID = "versionId";

    private static final ReentrantLock[] LOCKS = new ReentrantLock[LOCK_STRIPE_COUNT];

    static {
        for (int i = 0; i < LOCKS.length; i++) {
            LOCKS[i] = new ReentrantLock();
        }
    }

    private final Path root;

    private final UploadScopePolicy scopes;

    DirectUploadRepository(Path root) throws IOException {
        this(root, UploadScopePolicy::requireValid);
    }

    DirectUploadRepository(Path root, UploadScopePolicy scopes) throws IOException {
        this.scopes = Objects.requireNonNull(scopes, "scopes");
        this.root = root.toAbsolutePath().normalize();
        safe(this.root);
        Files.createDirectories(this.root);
    }

    static String scopeKey(String scope) {
        UploadScopePolicy.requireValid(scope);
        try {
            return UploadHashes.sha256(new ByteArrayInputStream(scope.getBytes(StandardCharsets.UTF_8)));
        }
        catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    List<String> ids(String scope) throws IOException {
        checkScope(scope);
        Path dir = safe(root.resolve(scopeKey(scope)));
        if (!Files.exists(dir)) {
            return List.of();
        }
        try (var paths = Files.list(dir)) {
            return paths.map(p -> p.getFileName().toString()).filter(id -> id.matches(UPLOAD_ID_PATTERN)).toList();
        }
    }

    UploadCapacity capacity(UploadResourceLimits limits) {
        return UploadCapacity.forWorkspace(root, limits);
    }

    UploadCapacity.Usage usage(String scope, String id) throws IOException {
        Path scopeDir = safe(root.resolve(scopeKey(scope)));
        boolean existing = false;
        long active = 0;
        for (String taskId : ids(scope)) {
            var task = new Session(safe(scopeDir.resolve(taskId)), true).find();
            if (task != null) {
                existing |= taskId.equals(id);
                if (!task.completed()) {
                    active++;
                }
            }
        }
        return new UploadCapacity.Usage(existing, active, 0);
    }

    <T> T locked(String scope, String id, Operation<T> operation) throws IOException {
        return locked(scope, id, false, operation);
    }

    <T> T create(String scope, String id, Operation<T> operation) throws IOException {
        return locked(scope, id, true, operation);
    }

    private <T> T locked(String scope, String id, boolean create, Operation<T> operation) throws IOException {
        checkScope(scope);
        if (id == null || !id.matches(UPLOAD_ID_PATTERN)) {
            throw new IllegalArgumentException("Invalid direct upload ID");
        }
        Path dir = safe(root.resolve(scopeKey(scope)).resolve(id));
        return locked(dir, create, operation);
    }

    int cleanAll(Operation<Integer> operation) throws IOException {
        return UploadTaskDiscovery.clean(root, UPLOAD_ID_PATTERN, dir -> locked(safe(dir), false, operation));
    }

    private <T> T locked(Path dir, boolean create, Operation<T> operation) throws IOException {
        ReentrantLock local = LOCKS[Math.floorMod(dir.hashCode(), LOCKS.length)];
        local.lock();
        try {
            Path lockFile = safe(dir.resolve(LOCK_FILE));
            if (create) {
                Files.createDirectories(dir);
            }
            else if (!Files.exists(lockFile)) {
                // 不存在的任务使用缺失快照，既不落盘，也不读取并发创建中的任务。
                return operation.run(new Session(dir, false));
            }
            Set<StandardOpenOption> options = create ? Set.of(StandardOpenOption.CREATE, StandardOpenOption.WRITE)
                    : Set.of(StandardOpenOption.WRITE);
            try (var channel = FileChannel.open(lockFile, options); var lock = channel.lock()) {
                return operation.run(new Session(dir, true));
            }
        }
        finally {
            local.unlock();
        }
    }

    private Path safe(Path path) throws IOException {
        if (!path.startsWith(root)) {
            throw new IOException("Direct upload path escapes root");
        }
        for (Path p = path; p != null; p = p.getParent()) {
            if (Files.isSymbolicLink(p)) {
                throw new IOException("Symbolic links are not allowed in direct upload workspace");
            }
        }
        return path;
    }

    void checkScope(String scope) {
        UploadScopePolicy.requireValid(scope);
        scopes.check(scope);
    }

    final class Session {

        private final Path dir;

        private final boolean directoryExists;

        Session(Path dir, boolean directoryExists) {
            this.dir = dir;
            this.directoryExists = directoryExists;
        }

        String uploadId() {
            return dir.getFileName().toString();
        }

        Task find() throws IOException {
            if (!directoryExists) {
                return null;
            }
            Path path = safe(dir.resolve(METADATA_FILE));
            if (!Files.exists(path)) {
                return null;
            }
            Properties p = new Properties();
            try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                p.load(reader);
            }
            catch (NoSuchFileException cleaned) {
                return null;
            }
            try {
                Task task = new Task(p.getProperty(REMOTE_ID), p.getProperty(BUCKET), p.getProperty(OBJECT_KEY),
                        Long.parseLong(p.getProperty(FILE_SIZE)), Long.parseLong(p.getProperty(PART_SIZE)),
                        Long.parseLong(p.getProperty(LAST_TOUCHED)),
                        S3ChecksumAlgorithm.valueOf(p.getProperty(CHECKSUM_ALGORITHM)),
                        UploadContentTypes.normalize(p.getProperty(CONTENT_TYPE)), p.getProperty(FILE_NAME),
                        completedMetadata(p));
                validateTask(task);
                return task;
            }
            catch (RuntimeException ex) {
                throw new IOException("Invalid direct upload metadata", ex);
            }
        }

        Task require() throws IOException {
            Task task = find();
            if (task == null) {
                throw new IllegalArgumentException("Direct upload not found in this scope");
            }
            return task;
        }

        void save(Task task) throws IOException {
            if (!directoryExists) {
                throw new IllegalStateException("Cannot save a missing direct upload session");
            }
            Properties p = new Properties();
            p.setProperty(REMOTE_ID, task.remoteId());
            p.setProperty(BUCKET, task.bucket());
            p.setProperty(OBJECT_KEY, task.key());
            p.setProperty(FILE_SIZE, Long.toString(task.size()));
            p.setProperty(PART_SIZE, Long.toString(task.partSize()));
            p.setProperty(LAST_TOUCHED, Long.toString(task.touched()));
            p.setProperty(COMPLETED, Boolean.toString(task.completed()));
            p.setProperty(CHECKSUM_ALGORITHM, task.checksumAlgorithm().name());
            p.setProperty(CONTENT_TYPE, task.contentType());
            p.setProperty(FILE_NAME, task.fileName());
            if (task.completedMetadata() != null) {
                p.setProperty(ETAG, task.completedMetadata().eTag());
                if (task.completedMetadata().lastModified() != null) {
                    p.setProperty(LAST_MODIFIED, task.completedMetadata().lastModified().toString());
                }
                if (task.completedMetadata().versionId() != null) {
                    p.setProperty(VERSION_ID, task.completedMetadata().versionId());
                }
            }
            Path temp = safe(dir.resolve(METADATA_TEMP_FILE));
            try {
                try (var writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                    p.store(writer, null);
                }
                Files.move(temp, safe(dir.resolve(METADATA_FILE)), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            }
            finally {
                Files.deleteIfExists(temp);
            }
        }

        void remove() throws IOException {
            Files.deleteIfExists(safe(dir.resolve(METADATA_TEMP_FILE)));
            Files.deleteIfExists(safe(dir.resolve(METADATA_FILE)));
        }

    }

    private static FileMetadata completedMetadata(Properties p) {
        if (!Boolean.parseBoolean(p.getProperty(COMPLETED))) {
            return null;
        }
        return new FileMetadata(Long.parseLong(p.getProperty(FILE_SIZE)), p.getProperty(CONTENT_TYPE),
                p.getProperty(ETAG),
                p.getProperty(LAST_MODIFIED) == null ? null : java.time.Instant.parse(p.getProperty(LAST_MODIFIED)),
                p.getProperty(VERSION_ID));
    }

    private static void validateTask(Task task) {
        StoredFile.validateFileName(task.fileName());
        if (task.remoteId() == null || task.bucket() == null || task.key() == null || task.size() <= 0
                || task.partSize() < S3UploadOptions.MIN_PART_SIZE || task.partSize() > S3UploadOptions.MAX_PART_SIZE
                || task.totalParts() > S3UploadProtocol.MAX_PARTS) {
            throw new IllegalArgumentException("Invalid direct task");
        }
    }

    record Task(String remoteId, String bucket, String key, long size, long partSize, long touched,
            S3ChecksumAlgorithm checksumAlgorithm, String contentType, String fileName,
            FileMetadata completedMetadata) {

        boolean completed() {
            return completedMetadata != null;
        }

        int totalParts() {
            return Math.toIntExact(1 + (size - 1) / partSize);
        }

        long partBytes(int number) {
            if (number < S3UploadProtocol.FIRST_PART_NUMBER || number > totalParts()) {
                throw new IllegalArgumentException("Invalid direct part number");
            }
            return Math.min(partSize, size - (number - 1L) * partSize);
        }

        Task touch(long now) {
            return new Task(remoteId, bucket, key, size, partSize, now, checksumAlgorithm, contentType, fileName,
                    completedMetadata);
        }

        Task finish(long now, FileMetadata metadata) {
            return new Task(remoteId, bucket, key, size, partSize, now, checksumAlgorithm, contentType, fileName,
                    metadata);
        }
    }

    @FunctionalInterface
    interface Operation<T> {

        T run(Session session) throws IOException;

    }

}
