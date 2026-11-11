package quick.start.boot.upload;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** 上传生命周期编排；持久化、锁、内容校验及最终存储由各自组件负责。 */
final class DefaultUploadOperations implements UploadOperations {

    private final LocalUploadRepository repository;

    private final UploadIntegrity integrity;

    private final UploadOptions options;

    private final FileStorage storage;

    private final Clock clock;

    private final UploadCapacity capacity;

    /** root 专用于当前存储后端的任务暂存，切换后端时使用新的 root。 */
    DefaultUploadOperations(Path root, UploadOptions options, FileStorage storage) throws IOException {
        this(root, options, storage, Clock.systemUTC());
    }

    DefaultUploadOperations(Path root, UploadOptions options, FileStorage storage, Clock clock) throws IOException {
        this(root, options, storage, clock, UploadScopePolicy::requireValid);
    }

    DefaultUploadOperations(Path root, UploadOptions options, FileStorage storage, Clock clock,
            UploadScopePolicy scopes) throws IOException {
        this.options = Objects.requireNonNull(options, "options");
        this.storage = Objects.requireNonNull(storage, "storage");
        this.repository = new LocalUploadRepository(root, scopes);
        this.integrity = new UploadIntegrity(options.bufferSize());
        this.clock = Objects.requireNonNull(clock, "clock");
        this.capacity = UploadCapacity.forWorkspace(root, options.resources());
    }

    @Override
    public UploadStatus init(String scope, UploadRequest request) throws IOException {
        repository.checkScope(scope);
        UploadTask requested = validate(request);
        String id = UploadIntegrity
            .key(requested.fileHash() + ":" + requested.fileSize() + ":" + requested.contentType());
        return capacity.admit(scope, id, options.resources().reservation(requested.fileSize()),
                (owner, uploadId) -> repository.usage(owner, uploadId, options.resources()),
                () -> repository.create(scope, id, session -> {
                    Optional<UploadTask> existing = session.find();
                    UploadTask task = existing.orElse(requested);
                    if (existing.isEmpty()) {
                        session.save(task);
                    }
                    boolean completed = completed(session, task).isPresent();
                    if (!completed && task.chunkSize() != requested.chunkSize()) {
                        throw new IllegalArgumentException("Active upload uses a different chunk size");
                    }
                    return status(id, session, task, completed);
                }));
    }

    @Override
    public UploadStatus status(String scope, String uploadId) throws IOException {
        return repository.locked(scope, uploadId, session -> {
            UploadTask task = session.require();
            return status(uploadId, session, task, completed(session, task).isPresent());
        });
    }

    /** 调用方负责关闭输入流；校验成功的同编号重传可替换旧分片。 */
    @Override
    public void uploadChunk(String scope, String uploadId, int chunkNo, InputStream input, String expectedHash)
            throws IOException {
        Objects.requireNonNull(input, "input");
        String hash = expectedHash == null ? null : UploadIntegrity.validHash(expectedHash);
        repository.locked(scope, uploadId, session -> {
            UploadTask task = session.require();
            task.chunkBytes(chunkNo);
            if (completed(session, task).isPresent()) {
                throw new IllegalStateException("Upload already completed");
            }
            session.clearWorkFiles();
            integrity.writeChunk(session, task, chunkNo, input, hash);
            session.save(task);
            return null;
        });
    }

    /** 完整校验后发布到存储后端；只有后端确认成功才删除本地分片。 */
    @Override
    public StoredFile complete(String scope, String uploadId) throws IOException {
        return repository.locked(scope, uploadId, session -> {
            UploadTask task = session.require();
            Optional<StoredFile> existing = completed(session, task);
            if (existing.isPresent()) {
                session.clearStaging();
                return existing.get();
            }
            try (var lease = capacity.publish()) {
                return publish(session, task);
            }
        });
    }

    private StoredFile publish(LocalUploadRepository.Session session, UploadTask task) throws IOException {
        session.clearWorkFiles();
        Path merged = integrity.merge(session, task);
        try {
            StoredFile result = storage.store(session.storageKey(), merged, task.fileSize(), task.fileHash(),
                    task.contentType(), task.fileName());
            session.saveCompletedFile(result);
            session.clearStaging();
            return result;
        }
        finally {
            Files.deleteIfExists(merged);
        }
    }

    @Override
    public int cleanExpired(String scope) throws IOException {
        return UploadCleanupBatch.clean(repository.taskIds(scope),
                id -> repository.locked(scope, id, this::cleanExpired));
    }

    @Override
    public int cleanExpired() throws IOException {
        return repository.cleanAll(this::cleanExpired);
    }

    private int cleanExpired(LocalUploadRepository.Session session) throws IOException {
        long cutoff = clock.millis() - options.idleTimeout().toMillis();
        Optional<UploadTask> task = session.find();
        if (task.isEmpty() || session.lastWrite() >= cutoff) {
            return 0;
        }
        if (completed(session, task.get()).isPresent()) {
            session.clearStaging();
            return 0;
        }
        session.expire();
        return 1;
    }

    private UploadTask validate(UploadRequest request) {
        Objects.requireNonNull(request, "request");
        StoredFile.validateFileName(request.fileName());
        if (request.fileName().length() > options.maxFileNameLength() || request.fileSize() < 0
                || request.fileSize() > options.maxFileSize() || request.chunkSize() <= 0
                || request.chunkSize() > options.maxChunkSize()) {
            throw new IllegalArgumentException("Invalid upload metadata or size limits");
        }
        long count = request.fileSize() == 0 ? 0 : 1 + (request.fileSize() - 1) / request.chunkSize();
        if (count > options.maxChunks()) {
            throw new IllegalArgumentException("Too many chunks (maximum " + options.maxChunks() + ")");
        }
        return new UploadTask(request.fileName(), request.fileSize(), UploadIntegrity.validHash(request.fileHash()),
                request.chunkSize(), (int) count, request.contentType());
    }

    private Optional<StoredFile> completed(LocalUploadRepository.Session session, UploadTask task) throws IOException {
        Optional<StoredFile> saved = session.completedFile();
        if (saved.isPresent()) {
            if (!saved.get().metadata().equals(storage.metadata(saved.get()))) {
                throw new IOException("Completed upload representation changed");
            }
            return saved;
        }
        Optional<StoredFile> recovered = storage.find(session.storageKey(), task.fileSize(), task.fileHash(),
                task.contentType(), task.fileName());
        if (recovered.isPresent()) {
            session.saveCompletedFile(recovered.get());
        }
        return recovered;
    }

    private UploadStatus status(String id, LocalUploadRepository.Session session, UploadTask task, boolean completed)
            throws IOException {
        return new UploadStatus(id, task.fileName(), task.fileSize(), task.chunkSize(), task.totalChunks(), completed,
                completed ? List.of() : session.uploadedChunks(task), task.contentType());
    }

}
