package quick.start.boot.upload;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.locks.ReentrantLock;

/** 本地任务仓：统一锁、任务编解码及暂存文件发现；不负责内容校验或远端存储。 */
final class LocalUploadRepository {

    private static final ReentrantLock[] LOCKS = new ReentrantLock[256];

    private static final String FILE_NAME = "fileName";

    private static final String FILE_SIZE = "fileSize";

    private static final String FILE_HASH = "fileHash";

    private static final String CHUNK_SIZE = "chunkSize";

    private static final String TOTAL_CHUNKS = "totalChunks";

    private static final String CONTENT_TYPE = "contentType";

    private static final String LOCATION = "location";

    private static final String ETAG = "eTag";

    private static final String LAST_MODIFIED = "lastModified";

    private static final String VERSION_ID = "versionId";

    static {
        for (int i = 0; i < LOCKS.length; i++) {
            LOCKS[i] = new ReentrantLock();
        }
    }

    private final Path root;

    private final UploadScopePolicy scopes;

    LocalUploadRepository(Path root, UploadScopePolicy scopes) throws IOException {
        this.scopes = Objects.requireNonNull(scopes, "scopes");
        this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
        UploadPaths.safe(this.root, this.root);
        Files.createDirectories(this.root);
    }

    List<String> taskIds(String scope) throws IOException {
        Path dir = scopeDirectory(scope);
        if (!Files.exists(dir)) {
            return List.of();
        }
        try (var paths = Files.list(dir)) {
            return paths.map(p -> p.getFileName().toString()).filter(id -> id.matches(UploadPaths.ID_PATTERN)).toList();
        }
    }

    UploadCapacity.Usage usage(String scope, String id, UploadResourceLimits limits) throws IOException {
        Path requestedScope = scopeDirectory(scope);
        Path requested = UploadPaths.safe(root, requestedScope.resolve(id));
        boolean existing = new Session(requested, "").find().isPresent();
        long active = 0;
        long reserved = 0;
        for (Path scopeDir : scopeDirectories(requestedScope, limits.maxStagingBytes() > 0)) {
            try (var paths = Files.list(scopeDir)) {
                for (Path dir : paths.filter(p -> p.getFileName().toString().matches(UploadPaths.ID_PATTERN))
                    .toList()) {
                    Session session = new Session(UploadPaths.safe(root, dir), "");
                    Optional<UploadTask> task = session.find();
                    if (task.isPresent() && session.occupiesCapacity()) {
                        if (scopeDir.equals(requestedScope)) {
                            active++;
                        }
                        reserved = addReservation(reserved, limits.reservation(task.get().fileSize()));
                    }
                }
            }
        }
        return new UploadCapacity.Usage(existing, active, reserved);
    }

    private List<Path> scopeDirectories(Path requested, boolean allScopes) throws IOException {
        if (!allScopes) {
            return Files.exists(requested) ? List.of(requested) : List.of();
        }
        try (var paths = Files.list(root)) {
            List<Path> result = new ArrayList<>();
            for (Path path : paths.filter(p -> p.getFileName().toString().matches(UploadPaths.ID_PATTERN)).toList()) {
                result.add(UploadPaths.safe(root, path));
            }
            return result;
        }
    }

    private long addReservation(long current, long additional) {
        if (additional > Long.MAX_VALUE - current) {
            throw new UploadLimitExceededException(UploadLimitExceededException.Limit.STAGING_BYTES);
        }
        return current + additional;
    }

    <T> T locked(String scope, String id, Operation<T> operation) throws IOException {
        return locked(scope, id, false, operation);
    }

    <T> T create(String scope, String id, Operation<T> operation) throws IOException {
        return locked(scope, id, true, operation);
    }

    int cleanAll(Operation<Integer> operation) throws IOException {
        return UploadTaskDiscovery.clean(root, UploadPaths.ID_PATTERN, dir -> {
            if (!Files.exists(UploadPaths.safe(root, dir.resolve(UploadPaths.LOCK)))) {
                return 0;
            }
            return locked(dir.getParent(), dir.getFileName().toString(), false, operation);
        });
    }

    private <T> T locked(String scope, String id, boolean create, Operation<T> operation) throws IOException {
        return locked(scopeDirectory(scope), id, create, operation);
    }

    private <T> T locked(Path scopeDir, String id, boolean create, Operation<T> operation) throws IOException {
        if (id == null || !id.matches(UploadPaths.ID_PATTERN)) {
            throw new IllegalArgumentException("Invalid upload ID");
        }
        Path dir = UploadPaths.safe(root, scopeDir.resolve(id));
        ReentrantLock local = LOCKS[Math.floorMod(dir.hashCode(), LOCKS.length)];
        local.lock();
        try {
            Session session = new Session(dir, scopeDir.getFileName() + "/" + id);
            Path lockFile = session.path(UploadPaths.LOCK);
            if (create) {
                Files.createDirectories(dir);
            }
            else if (!Files.exists(lockFile)) {
                throw new IllegalArgumentException("Upload not found in this scope");
            }
            var openOptions = create ? java.util.Set.of(StandardOpenOption.CREATE, StandardOpenOption.WRITE)
                    : java.util.Set.of(StandardOpenOption.WRITE);
            try (FileChannel channel = FileChannel.open(lockFile, openOptions); FileLock lock = channel.lock()) {
                return operation.run(session);
            }
        }
        finally {
            local.unlock();
        }
    }

    private Path scopeDirectory(String scope) throws IOException {
        checkScope(scope);
        return UploadPaths.safe(root, root.resolve(UploadIntegrity.key(scope)));
    }

    void checkScope(String scope) {
        UploadScopePolicy.requireValid(scope);
        scopes.check(scope);
    }

    final class Session {

        private final Path directory;

        private final String storageKey;

        private Session(Path directory, String storageKey) {
            this.directory = directory;
            this.storageKey = storageKey;
        }

        String storageKey() {
            return storageKey;
        }

        Path path(String name) throws IOException {
            return UploadPaths.safe(root, directory.resolve(name));
        }

        Path chunk(int number) throws IOException {
            return path(number + UploadPaths.PART_SUFFIX);
        }

        Optional<UploadTask> find() throws IOException {
            Path metadata = path(UploadPaths.METADATA);
            if (!Files.exists(metadata)) {
                return Optional.empty();
            }
            Properties properties = new Properties();
            try (Reader reader = Files.newBufferedReader(metadata, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            catch (java.nio.file.NoSuchFileException cleaned) {
                return Optional.empty();
            }
            try {
                return Optional.of(new UploadTask(properties.getProperty(FILE_NAME),
                        Long.parseLong(properties.getProperty(FILE_SIZE)), properties.getProperty(FILE_HASH),
                        Long.parseLong(properties.getProperty(CHUNK_SIZE)),
                        Integer.parseInt(properties.getProperty(TOTAL_CHUNKS)),
                        UploadContentTypes.normalize(properties.getProperty(CONTENT_TYPE))));
            }
            catch (RuntimeException ex) {
                throw new IOException("Invalid upload metadata", ex);
            }
        }

        UploadTask require() throws IOException {
            return find().orElseThrow(() -> new IllegalArgumentException("Upload not found in this scope"));
        }

        void save(UploadTask task) throws IOException {
            Properties properties = new Properties();
            properties.setProperty(FILE_NAME, task.fileName());
            properties.setProperty(FILE_SIZE, Long.toString(task.fileSize()));
            properties.setProperty(FILE_HASH, task.fileHash());
            properties.setProperty(CHUNK_SIZE, Long.toString(task.chunkSize()));
            properties.setProperty(TOTAL_CHUNKS, Integer.toString(task.totalChunks()));
            properties.setProperty(CONTENT_TYPE, task.contentType());
            Path temporary = path(UploadPaths.METADATA_TEMP);
            try {
                try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                    properties.store(writer, null);
                }
                UploadPaths.publish(temporary, path(UploadPaths.METADATA));
            }
            finally {
                Files.deleteIfExists(temporary);
            }
        }

        Optional<StoredFile> completedFile() throws IOException {
            Path file = path(UploadPaths.COMPLETED_METADATA);
            if (!Files.exists(file)) {
                return Optional.empty();
            }
            Properties p = new Properties();
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(reader);
            }
            try {
                return Optional.of(new StoredFile(java.net.URI.create(p.getProperty(LOCATION)),
                        p.getProperty(FILE_NAME), p.getProperty(FILE_HASH),
                        new FileMetadata(Long.parseLong(p.getProperty(FILE_SIZE)), p.getProperty(CONTENT_TYPE),
                                p.getProperty(ETAG),
                                p.getProperty(LAST_MODIFIED) == null ? null
                                        : java.time.Instant.parse(p.getProperty(LAST_MODIFIED)),
                                p.getProperty(VERSION_ID))));
            }
            catch (RuntimeException ex) {
                throw new IOException("Invalid completed upload record", ex);
            }
        }

        void saveCompletedFile(StoredFile file) throws IOException {
            Properties p = new Properties();
            p.setProperty(LOCATION, file.location().toString());
            p.setProperty(FILE_NAME, file.fileName());
            p.setProperty(FILE_HASH, file.sha256());
            p.setProperty(FILE_SIZE, Long.toString(file.fileSize()));
            p.setProperty(CONTENT_TYPE, file.contentType());
            p.setProperty(ETAG, file.metadata().eTag());
            if (file.metadata().lastModified() != null) {
                p.setProperty(LAST_MODIFIED, file.metadata().lastModified().toString());
            }
            if (file.versionId() != null) {
                p.setProperty(VERSION_ID, file.versionId());
            }
            Path temporary = path(UploadPaths.COMPLETED_METADATA_TEMP);
            try {
                try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                    p.store(writer, null);
                }
                UploadPaths.publish(temporary, path(UploadPaths.COMPLETED_METADATA));
            }
            finally {
                Files.deleteIfExists(temporary);
            }
        }

        List<Integer> uploadedChunks(UploadTask task) throws IOException {
            List<Integer> uploaded = new ArrayList<>();
            for (int i = UploadOperations.FIRST_CHUNK_NUMBER; i <= task.totalChunks(); i++) {
                Path part = chunk(i);
                if (Files.isRegularFile(part, LinkOption.NOFOLLOW_LINKS) && Files.size(part) == task.chunkBytes(i)) {
                    uploaded.add(i);
                }
            }
            return uploaded;
        }

        long lastWrite() throws IOException {
            return Files.getLastModifiedTime(path(UploadPaths.METADATA)).toMillis();
        }

        boolean occupiesCapacity() throws IOException {
            if (completedFile().isEmpty()) {
                return true;
            }
            try (var paths = Files.list(directory)) {
                return paths.map(p -> p.getFileName().toString())
                    .anyMatch(name -> name.matches("[0-9]+\\.part") || name.equals(UploadPaths.MERGING)
                            || name.equals(UploadPaths.CHUNK_TEMP));
            }
        }

        void clearWorkFiles() throws IOException {
            for (String name : List.of(UploadPaths.MERGING, UploadPaths.CHUNK_TEMP, UploadPaths.METADATA_TEMP,
                    UploadPaths.COMPLETED_METADATA_TEMP)) {
                Files.deleteIfExists(path(name));
            }
        }

        void clearStaging() throws IOException {
            try (var paths = Files.list(directory)) {
                for (Path part : paths.filter(p -> p.getFileName().toString().matches("[0-9]+\\.part")).toList()) {
                    Files.deleteIfExists(UploadPaths.safe(root, part));
                }
            }
            clearWorkFiles();
        }

        void expire() throws IOException {
            clearStaging();
            // 锁文件不删除，否则其他进程可能继续持有旧 inode 的锁。
            Files.delete(path(UploadPaths.METADATA));
        }

    }

    @FunctionalInterface
    interface Operation<T> {

        T run(Session session) throws IOException;

    }

}
