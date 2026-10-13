package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.net.URI;
import java.util.Optional;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DefaultUploadOperationsTest {

    @TempDir
    Path root;

    private static final String SCOPE = "tenant:1/user:2";

    private static final byte[] CONTENT = "你好abcdef".getBytes(StandardCharsets.UTF_8);

    @Test
    void resumesAfterRestartAndPublishesInOrderThenInstantUploads() throws Exception {
        var service = localOperations();
        var request = request(CONTENT, 5);
        var task = service.init(SCOPE, request);
        upload(service, task.uploadId(), 3, CONTENT, 5);
        upload(service, task.uploadId(), 1, CONTENT, 5);

        try (var files = Files.walk(root)) {
            assertThat(files.filter(p -> p.getFileName().toString().endsWith(".part"))
                .map(p -> p.getFileName().toString())
                .toList()).containsExactlyInAnyOrder("1.part", "3.part");
        }

        var restarted = localOperations();
        assertThat(restarted.init(SCOPE, request).uploadedChunks()).containsExactly(1, 3);
        upload(restarted, task.uploadId(), 2, CONTENT, 5);
        upload(restarted, task.uploadId(), 2, CONTENT, 5);
        var completed = restarted.complete(SCOPE, task.uploadId());
        Path result = Path.of(completed.location());
        assertThat(Files.readAllBytes(result)).isEqualTo(CONTENT);
        assertThat(restarted.complete(SCOPE, task.uploadId())).isEqualTo(completed);
        assertThat(restarted.init(SCOPE, request(CONTENT, 6)).completed()).isTrue();
        assertThat(restarted.status(SCOPE, task.uploadId()).uploadedChunks()).isEmpty();
        assertThat(completed.fileName()).isEqualTo(request.fileName());
        assertThat(localOperations().complete(SCOPE, task.uploadId())).isEqualTo(completed);
        try (var files = Files.list(result.getParent())) {
            assertThat(files.map(p -> p.getFileName().toString()).toList()).containsExactlyInAnyOrder("task.lock",
                    "task.properties", "content.bin", "completed.properties");
        }
        Files.setLastModifiedTime(result,
                java.nio.file.attribute.FileTime.from(completed.metadata().lastModified().plusSeconds(10)));
        assertThatThrownBy(() -> localOperations().complete(SCOPE, task.uploadId())).isInstanceOf(IOException.class)
            .hasMessageContaining("changed");
    }

    @Test
    void persistsContentTypeAndKeepsDifferentTypesInSeparateTasks() throws Exception {
        class RecordingStorage implements FileStorage {

            String storedType;

            @Override
            public FileMetadata metadata(StoredFile file) {
                return file.metadata();
            }

            @Override
            public java.io.InputStream open(StoredFile file, FileMetadata snapshot, long offset, long length) {
                throw new UnsupportedOperationException("Publication fixture");
            }

            @Override
            public Optional<StoredFile> find(String key, long size, String hash, String contentType, String fileName) {
                return Optional.empty();
            }

            @Override
            public StoredFile store(String key, Path file, long size, String hash, String contentType,
                    String fileName) {
                storedType = contentType;
                return new StoredFile(file.toUri(), fileName, hash,
                        new quick.start.boot.upload.FileMetadata(size, contentType, "\"tag\"", null, null));
            }

        }
        var storage = new RecordingStorage();
        var service = new DefaultUploadOperations(root, UploadOptions.defaults(), storage);
        String hash = UploadHashes.sha256(stream(CONTENT));
        var request = new UploadRequest("document.pdf", CONTENT.length, hash, CONTENT.length, "application/pdf");
        var task = service.init(SCOPE, request);
        upload(service, task.uploadId(), UploadOperations.FIRST_CHUNK_NUMBER, CONTENT, CONTENT.length);
        var restarted = new DefaultUploadOperations(root, UploadOptions.defaults(), storage);
        assertThat(restarted.init(SCOPE, request).uploadId()).isEqualTo(task.uploadId());
        assertThat(restarted.status(SCOPE, task.uploadId()).contentType()).isEqualTo("application/pdf");
        assertThat(restarted.init(SCOPE, new UploadRequest("document.bin", CONTENT.length, hash, CONTENT.length))
            .uploadId()).isNotEqualTo(task.uploadId());
        assertThat(restarted.complete(SCOPE, task.uploadId()).contentType()).isEqualTo("application/pdf");
        assertThat(storage.storedType).isEqualTo("application/pdf");
    }

    @Test
    void validatesConcreteContentTypesAndDefaultsWhenOmitted() {
        assertThat(new UploadRequest("file", 0, "a".repeat(64), 4).contentType()).isEqualTo(UploadContentTypes.DEFAULT);
        assertThat(new UploadRequest("file", 0, "a".repeat(64), 4, null).contentType())
            .isEqualTo(UploadContentTypes.DEFAULT);
        assertThat(UploadContentTypes.normalize("IMAGE/PNG")).isEqualTo("image/png");
        for (String invalid : List.of("", "not-a-type", "image/*", "*/*", "application/pdf\r\nX-Test: bad",
                "a".repeat(257))) {
            assertThatThrownBy(() -> new UploadRequest("file", 0, "a".repeat(64), 4, invalid))
                .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void singleChunkUsesNumberOne() throws Exception {
        var service = localOperations();
        var task = service.init(SCOPE, request(CONTENT, CONTENT.length + 1));
        assertThat(task.totalChunks()).isEqualTo(1);
        upload(service, task.uploadId(), UploadOperations.FIRST_CHUNK_NUMBER, CONTENT, CONTENT.length + 1);
        assertThat(service.status(SCOPE, task.uploadId()).uploadedChunks()).containsExactly(1);
        assertThat(Files.readAllBytes(Path.of(service.complete(SCOPE, task.uploadId()).location()))).isEqualTo(CONTENT);
    }

    @Test
    void scopesDoNotShareFilesOrResumeTasks() throws Exception {
        var service = localOperations();
        var task = service.init(SCOPE, request(CONTENT, 4));
        assertThatThrownBy(() -> service.status("another-tenant", task.uploadId()))
            .isInstanceOf(IllegalArgumentException.class);
        for (int i = UploadOperations.FIRST_CHUNK_NUMBER; i <= task.totalChunks(); i++) {
            upload(service, task.uploadId(), i, CONTENT, 4);
        }
        service.complete(SCOPE, task.uploadId());
        assertThat(service.init("another-tenant", request(CONTENT, 4)).completed()).isFalse();
        assertThatThrownBy(() -> service.init(" ", request(CONTENT, 4))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsIncompleteMergeAndInvalidChunkWithoutPublishingPartialData() throws Exception {
        var service = localOperations();
        var task = service.init(SCOPE, request(CONTENT, 4));
        assertThatThrownBy(() -> service.complete(SCOPE, task.uploadId())).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.uploadChunk(SCOPE, task.uploadId(), -1, stream(new byte[4]), null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.uploadChunk(SCOPE, task.uploadId(), 0, stream(new byte[4]), null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(
                () -> service.uploadChunk(SCOPE, task.uploadId(), task.totalChunks() + 1, stream(new byte[4]), null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.uploadChunk(SCOPE, task.uploadId(), 1, stream(new byte[5]), null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.uploadChunk(SCOPE, task.uploadId(), 1, stream(new byte[3]), null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.uploadChunk(SCOPE, task.uploadId(), 1, stream(new byte[4]), "0".repeat(64)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(service.status(SCOPE, task.uploadId()).uploadedChunks()).isEmpty();
    }

    @Test
    void interruptedStreamDoesNotOverwritePreviouslyAcceptedChunk() throws Exception {
        var service = localOperations();
        var task = service.init(SCOPE, request(CONTENT, 4));
        upload(service, task.uploadId(), 1, CONTENT, 4);
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("Disconnected");
            }
        };
        assertThatThrownBy(() -> service.uploadChunk(SCOPE, task.uploadId(), 1, broken, null))
            .isInstanceOf(IOException.class);
        assertThat(service.status(SCOPE, task.uploadId()).uploadedChunks()).containsExactly(1);
        upload(service, task.uploadId(), 2, CONTENT, 4);
        upload(service, task.uploadId(), 3, CONTENT, 4);
        assertThat(Files.readAllBytes(Path.of(service.complete(SCOPE, task.uploadId()).location()))).isEqualTo(CONTENT);
    }

    @Test
    void wholeFileHashFailureCanBeRepairedAndRetried() throws Exception {
        var service = localOperations();
        var task = service.init(SCOPE, request(CONTENT, 4));
        service.uploadChunk(SCOPE, task.uploadId(), 1, stream(new byte[4]), null);
        upload(service, task.uploadId(), 2, CONTENT, 4);
        upload(service, task.uploadId(), 3, CONTENT, 4);
        assertThatThrownBy(() -> service.complete(SCOPE, task.uploadId())).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("SHA-256");
        assertThat(service.status(SCOPE, task.uploadId()).completed()).isFalse();
        upload(service, task.uploadId(), 1, CONTENT, 4);
        assertThat(Files.readAllBytes(Path.of(service.complete(SCOPE, task.uploadId()).location()))).isEqualTo(CONTENT);
    }

    @Test
    void concurrentInstancesInitializeUploadAndCompleteIdempotently() throws Exception {
        var first = localOperations();
        var second = localOperations();
        var executor = Executors.newFixedThreadPool(4);
        try {
            var requests = List.<Callable<String>>of(() -> first.init(SCOPE, request(CONTENT, 4)).uploadId(),
                    () -> second.init(SCOPE, request(CONTENT, 4)).uploadId());
            var ids = executor.invokeAll(requests);
            String id = ids.get(0).get();
            assertThat(ids.get(1).get()).isEqualTo(id);
            var uploads = List.<Callable<Void>>of(() -> {
                upload(first, id, 1, CONTENT, 4);
                return null;
            }, () -> {
                upload(second, id, 2, CONTENT, 4);
                return null;
            }, () -> {
                upload(second, id, 3, CONTENT, 4);
                return null;
            });
            for (var future : executor.invokeAll(uploads)) {
                future.get();
            }
            var results = executor.invokeAll(
                    List.<Callable<StoredFile>>of(() -> first.complete(SCOPE, id), () -> second.complete(SCOPE, id)));
            assertThat(results.get(0).get()).isEqualTo(results.get(1).get());
            assertThat(Files.readAllBytes(Path.of(results.get(0).get().location()))).isEqualTo(CONTENT);
        }
        finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void expiresOnlyIdleIncompleteUploadsAndAllowsFreshInit() throws Exception {
        var service = localOperations();
        var task = service.init(SCOPE, request(CONTENT, 4));
        upload(service, task.uploadId(), 1, CONTENT, 4);
        try (var files = Files.walk(root)) {
            for (Path path : files.filter(p -> p.getFileName().toString().equals("task.properties")).toList()) {
                Files.setLastModifiedTime(path,
                        FileTime.fromMillis(System.currentTimeMillis() - Duration.ofDays(2).toMillis()));
            }
        }
        assertThat(service.cleanExpired("other")).isZero();
        assertThat(service.cleanExpired(SCOPE)).isEqualTo(1);
        assertThatThrownBy(() -> service.status(SCOPE, task.uploadId())).isInstanceOf(IllegalArgumentException.class);
        var fresh = service.init(SCOPE, request(CONTENT, 6));
        assertThat(fresh.uploadedChunks()).isEmpty();
        upload(service, fresh.uploadId(), 1, CONTENT, 6);
        upload(service, fresh.uploadId(), 2, CONTENT, 6);
        service.complete(SCOPE, fresh.uploadId());
        assertThat(service.cleanExpired(SCOPE)).isZero();
    }

    @Test
    void usesLongSizesForFiveGiBAndRejectsConflictingLayouts() throws Exception {
        var service = localOperations();
        var task = service.init(SCOPE,
                new UploadRequest("large.bin", 5L * 1024 * 1024 * 1024, "a".repeat(64), 8L * 1024 * 1024));
        assertThat(task.totalChunks()).isEqualTo(640);
        assertThat(task.fileSize()).isEqualTo(5368709120L);
        assertThatThrownBy(() -> service.init(SCOPE,
                new UploadRequest("large.bin", task.fileSize(), "a".repeat(64), 4L * 1024 * 1024)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.init(SCOPE, new UploadRequest("bad", 1, "not-sha256", 1)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.status(SCOPE, "../../escape")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void emptyFileAndOriginalFilenameNeverBecomeStoragePaths() throws Exception {
        var service = localOperations();
        assertThatThrownBy(() -> service.init(SCOPE,
                new UploadRequest("../../产品介绍.mov", 0, UploadHashes.sha256(stream(new byte[0])), 4)))
            .isInstanceOf(IllegalArgumentException.class);
        var task = service.init(SCOPE, new UploadRequest("产品介绍.mov", 0, UploadHashes.sha256(stream(new byte[0])), 4));
        assertThat(task.totalChunks()).isZero();
        assertThatThrownBy(() -> service.uploadChunk(SCOPE, task.uploadId(), UploadOperations.FIRST_CHUNK_NUMBER,
                stream(new byte[0]), null))
            .isInstanceOf(IllegalArgumentException.class);
        Path result = Path.of(service.complete(SCOPE, task.uploadId()).location());
        assertThat(result).startsWith(root);
        assertThat(result.getFileName().toString()).isEqualTo("content.bin");
        assertThat(Files.size(result)).isZero();
        assertThat(service.status(SCOPE, task.uploadId()).fileName()).isEqualTo("产品介绍.mov");
    }

    @Test
    void retriesOverStaleMergingFileAndRejectsDamagedCompletedFile() throws Exception {
        var service = localOperations();
        var task = service.init(SCOPE, request(CONTENT, 4));
        for (int i = UploadOperations.FIRST_CHUNK_NUMBER; i <= task.totalChunks(); i++) {
            upload(service, task.uploadId(), i, CONTENT, 4);
        }
        Path directory;
        try (var files = Files.walk(root)) {
            directory = files.filter(p -> p.getFileName().toString().equals("task.properties"))
                .findFirst()
                .orElseThrow()
                .getParent();
        }
        Files.writeString(directory.resolve("content.merging"), "interrupted merge");
        Path result = Path.of(localOperations().complete(SCOPE, task.uploadId()).location());
        assertThat(Files.readAllBytes(result)).isEqualTo(CONTENT);
        Files.write(result, new byte[1]);
        assertThatThrownBy(() -> service.complete(SCOPE, task.uploadId())).isInstanceOf(IOException.class)
            .hasMessageContaining("size mismatch");
        assertThatThrownBy(() -> service.init(SCOPE, request(CONTENT, 4))).isInstanceOf(IOException.class);
    }

    private UploadOperations localOperations() throws IOException {
        return new DefaultUploadOperations(root, UploadOptions.defaults(), new LocalFileStorage(root));
    }

    private static UploadRequest request(byte[] content, long chunkSize) throws IOException {
        return new UploadRequest("产品介绍.bin", content.length, UploadHashes.sha256(stream(content)), chunkSize);
    }

    @Test
    void configurableLimitsAndDefaultExpiryAreEnforced() throws Exception {
        var options = new UploadOptions(12, 6, 2, 1, 20, Duration.ofSeconds(1));
        var service = new DefaultUploadOperations(root, options, new LocalFileStorage(root));
        assertThatThrownBy(() -> service.init(SCOPE, request(CONTENT, 4))).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Too many chunks");
        assertThatThrownBy(() -> service.init(SCOPE, request(new byte[13], 6)))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.init(SCOPE, request(CONTENT, 7))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new UploadOptions(12, 6, 2, 0, 20, Duration.ofSeconds(1)))
            .isInstanceOf(IllegalArgumentException.class);
        var task = service.init(SCOPE, request(CONTENT, 6));
        upload(service, task.uploadId(), 1, CONTENT, 6);
        upload(service, task.uploadId(), 2, CONTENT, 6);
        assertThat(Files.readAllBytes(Path.of(service.complete(SCOPE, task.uploadId()).location()))).isEqualTo(CONTENT);
        assertThat(service.cleanExpired(SCOPE)).isZero();
    }

    @Test
    void remoteCommitWithLostResponseIsRecoveredWithoutReuploadOrPrematureChunkDeletion() throws Exception {
        class RemoteStorage implements FileStorage {

            StoredFile committed;

            int writes;

            @Override
            public FileMetadata metadata(StoredFile file) {
                return file.metadata();
            }

            @Override
            public java.io.InputStream open(StoredFile file, FileMetadata snapshot, long offset, long length) {
                throw new UnsupportedOperationException("Publication fixture");
            }

            @Override
            public Optional<StoredFile> find(String key, long size, String hash, String contentType, String fileName) {
                return Optional.ofNullable(committed);
            }

            @Override
            public StoredFile store(String key, Path file, long size, String hash, String contentType, String fileName)
                    throws IOException {
                assertThat(Files.readAllBytes(file)).isEqualTo(CONTENT);
                writes++;
                committed = new StoredFile(URI.create("s3://bucket/" + key), "file.bin", hash,
                        new quick.start.boot.upload.FileMetadata(size, contentType, "\"tag\"", null, null));
                throw new IOException("Response lost after commit");
            }

        }
        var storage = new RemoteStorage();
        var service = new DefaultUploadOperations(root, UploadOptions.defaults(), storage);
        var task = service.init(SCOPE, request(CONTENT, 4));
        for (int i = UploadOperations.FIRST_CHUNK_NUMBER; i <= task.totalChunks(); i++) {
            upload(service, task.uploadId(), i, CONTENT, 4);
        }
        assertThatThrownBy(() -> service.complete(SCOPE, task.uploadId())).isInstanceOf(IOException.class);
        try (var paths = Files.walk(root)) {
            assertThat(paths.filter(p -> p.getFileName().toString().endsWith(".part")).count()).isEqualTo(3);
        }
        var restarted = new DefaultUploadOperations(root, UploadOptions.defaults(), storage);
        assertThat(restarted.complete(SCOPE, task.uploadId())).isEqualTo(storage.committed);
        assertThat(storage.writes).isEqualTo(1);
        assertThat(restarted.init(SCOPE, request(CONTENT, 4)).completed()).isTrue();
        try (var paths = Files.walk(root)) {
            assertThat(paths.filter(p -> p.getFileName().toString().endsWith(".part")).count()).isZero();
        }
    }

    private static ByteArrayInputStream stream(byte[] content) {
        return new ByteArrayInputStream(content);
    }

    private static void upload(UploadOperations service, String id, int chunk, byte[] content, int chunkSize)
            throws IOException {
        byte[] part = java.util.Arrays.copyOfRange(content, (chunk - UploadOperations.FIRST_CHUNK_NUMBER) * chunkSize,
                Math.min(content.length, chunk * chunkSize));
        service.uploadChunk(SCOPE, id, chunk, stream(part), UploadHashes.sha256(stream(part)));
    }

}
