package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UploadExpiryRecoveryTest {

    @TempDir
    Path root;

    @Test
    void expiryRemovesAllPayloadAndTemporaryFilesButKeepsLock() throws Exception {
        var uploads = new DefaultUploadOperations(root, UploadOptions.defaults(),
                new LocalFileStorage(root.resolve("files")));
        var task = uploads.init("tenant", new UploadRequest("file", 1, "a".repeat(64), 1));
        uploads.uploadChunk("tenant", task.uploadId(), 1, new ByteArrayInputStream(new byte[] { 1 }), null);
        Path directory = root.resolve(UploadIntegrity.key("tenant")).resolve(task.uploadId());
        for (String name : new String[] { "chunk.tmp", "content.merging", "task.tmp", "completed.tmp" }) {
            Files.writeString(directory.resolve(name), "interrupted");
        }
        Files.setLastModifiedTime(directory.resolve("task.properties"),
                FileTime.fromMillis(System.currentTimeMillis() - Duration.ofDays(2).toMillis()));
        assertThat(uploads.cleanExpired("tenant")).isOne();
        try (var files = Files.list(directory)) {
            assertThat(files.map(p -> p.getFileName().toString())).containsExactly("task.lock");
        }
        assertThat(uploads.cleanExpired("tenant")).isZero();
    }

    @Test
    void failedDeletionKeepsMetadataAndRetryRemovesEverything() throws Exception {
        var uploads = new DefaultUploadOperations(root, UploadOptions.defaults(),
                new LocalFileStorage(root.resolve("files")));
        var task = uploads.init("tenant", new UploadRequest("file", 1, "a".repeat(64), 1));
        Path directory = root.resolve(UploadIntegrity.key("tenant")).resolve(task.uploadId());
        // 非空目录模拟临时文件无法删除，跨操作系统可复现。
        Path blocked = directory.resolve("completed.tmp");
        Files.createDirectory(blocked);
        Files.writeString(blocked.resolve("blocked"), "blocked");
        var other = uploads.init("tenant", new UploadRequest("other", 1, "b".repeat(64), 1));
        Path otherDirectory = root.resolve(UploadIntegrity.key("tenant")).resolve(other.uploadId());
        Files.setLastModifiedTime(otherDirectory.resolve("task.properties"),
                FileTime.fromMillis(System.currentTimeMillis() - Duration.ofDays(2).toMillis()));
        Files.setLastModifiedTime(directory.resolve("task.properties"),
                FileTime.fromMillis(System.currentTimeMillis() - Duration.ofDays(2).toMillis()));
        assertThatThrownBy(() -> uploads.cleanExpired("tenant")).isInstanceOf(IOException.class);
        assertThat(directory.resolve("task.properties")).exists();
        assertThat(otherDirectory.resolve("task.properties")).doesNotExist();
        Files.delete(blocked.resolve("blocked"));
        assertThat(uploads.cleanExpired("tenant")).isOne();
        assertThat(directory.resolve("task.properties")).doesNotExist();
        assertThat(blocked).doesNotExist();
    }

    @Test
    void cleanupReclaimsStagingOfCompletedTaskWithoutDeletingFinalFile() throws Exception {
        byte[] content = { 1 };
        var uploads = new DefaultUploadOperations(root, UploadOptions.defaults(),
                new LocalFileStorage(root.resolve("files")));
        var task = uploads.init("tenant",
                new UploadRequest("file", 1, UploadHashes.sha256(new ByteArrayInputStream(content)), 1));
        uploads.uploadChunk("tenant", task.uploadId(), 1, new ByteArrayInputStream(content), null);
        var result = uploads.complete("tenant", task.uploadId());
        Path directory = root.resolve(UploadIntegrity.key("tenant")).resolve(task.uploadId());
        Files.write(directory.resolve("1.part"), content);
        Files.writeString(directory.resolve("completed.tmp"), "interrupted");
        Files.setLastModifiedTime(directory.resolve("task.properties"),
                FileTime.fromMillis(System.currentTimeMillis() - Duration.ofDays(2).toMillis()));
        assertThat(uploads.cleanExpired("tenant")).isZero();
        assertThat(directory.resolve("1.part")).doesNotExist();
        assertThat(directory.resolve("completed.tmp")).doesNotExist();
        assertThat(directory.resolve("completed.properties")).exists();
        assertThat(Path.of(result.location())).hasBinaryContent(content);
    }

}
