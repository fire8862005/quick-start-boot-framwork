package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UploadResourceProcessTest {

    @TempDir
    Path root;

    @Test
    void processCrashReleasesTheSharedPublishSlotAndRetainsRetryableTask() throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        Process child = new ProcessBuilder(java, "-cp", classpath, Worker.class.getName(), root.toString())
            .redirectError(ProcessBuilder.Redirect.INHERIT)
            .start();
        var reader = Executors.newSingleThreadExecutor();
        try {
            var line = reader
                .submit(() -> new BufferedReader(new InputStreamReader(child.getInputStream())).readLine());
            assertThat(line.get(15, TimeUnit.SECONDS)).isEqualTo("PUBLISHING");
            var uploads = operations(root, new LocalFileStorage(root.resolve("files")));
            String id = create(uploads, "parent");
            assertThatThrownBy(() -> uploads.complete("parent", id)).isInstanceOf(UploadLimitExceededException.class);
            child.destroyForcibly();
            assertThat(child.waitFor(10, TimeUnit.SECONDS)).isTrue();
            assertThat(uploads.complete("parent", id).fileSize()).isEqualTo(1);
            var resumed = uploads.init("child", request());
            assertThat(uploads.complete("child", resumed.uploadId()).fileSize()).isEqualTo(1);
        }
        finally {
            child.destroyForcibly();
            child.waitFor(10, TimeUnit.SECONDS);
            reader.shutdownNow();
        }
    }

    private static DefaultUploadOperations operations(Path root, FileStorage storage) throws Exception {
        var limits = new UploadOptions(10, 10, 10, 4, 255, Duration.ofDays(1), new UploadResourceLimits(1, 4, 1));
        return new DefaultUploadOperations(root.resolve("tasks"), limits, storage);
    }

    private static UploadRequest request() throws Exception {
        return new UploadRequest("file", 1, UploadHashes.sha256(new ByteArrayInputStream(new byte[] { 1 })), 1);
    }

    private static String create(UploadOperations uploads, String scope) throws Exception {
        var task = uploads.init(scope, request());
        uploads.uploadChunk(scope, task.uploadId(), 1, new ByteArrayInputStream(new byte[] { 1 }), null);
        return task.uploadId();
    }

    public static class Worker {

        public static void main(String[] args) throws Exception {
            Path root = Path.of(args[0]);
            FileStorage storage = new LocalFileStorage(root.resolve("files"));
            FileStorage paused = new FileStorage() {
                @Override
                public Optional<StoredFile> find(String key, long size, String hash, String type, String name)
                        throws java.io.IOException {
                    return storage.find(key, size, hash, type, name);
                }

                @Override
                public StoredFile store(String key, Path file, long size, String hash, String type, String name)
                        throws java.io.IOException {
                    System.out.println("PUBLISHING");
                    System.out.flush();
                    System.in.read();
                    return storage.store(key, file, size, hash, type, name);
                }

                @Override
                public FileMetadata metadata(StoredFile file) throws java.io.IOException {
                    return storage.metadata(file);
                }

                @Override
                public java.io.InputStream open(StoredFile file, FileMetadata snapshot, long offset, long length) {
                    throw new UnsupportedOperationException();
                }
            };
            var uploads = operations(root, paused);
            uploads.complete("child", create(uploads, "child"));
        }

    }

}
