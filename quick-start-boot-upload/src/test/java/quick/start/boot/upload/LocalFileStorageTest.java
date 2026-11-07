package quick.start.boot.upload;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalFileStorageTest {

    @TempDir
    Path root;

    @Test
    void rejectsNonLocalOrIncompleteRecordsBeforeFileAccess() throws Exception {
        var storage = new LocalFileStorage(root);
        var metadata = new FileMetadata(1, "text/plain", "\"tag\"", null, null);
        URI location = root.resolve("content.bin").toUri();
        for (var file : List.of(new StoredFile(location, "file.txt", null, metadata),
                new StoredFile(location, "file.txt", "a".repeat(64),
                        new FileMetadata(1, "text/plain", "\"tag\"", null, "v1")),
                new StoredFile(URI.create("s3://bucket/key"), "file.txt", "a".repeat(64), metadata))) {
            assertThatThrownBy(() -> storage.metadata(file)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Expected a completed local file");
        }
    }

    @Test
    void rejectsEveryInvalidCompletedPathLayoutEvenWhenTheFileExists() throws Exception {
        var storage = new LocalFileStorage(root);
        String scope = "a".repeat(64);
        String id = "b".repeat(64);
        for (String relative : List.of(scope + "/content.bin", scope + "/" + id + "/extra/content.bin",
                "bad/" + id + "/content.bin", scope + "/bad/content.bin", scope + "/" + id + "/other.bin")) {
            Path path = root.resolve(relative);
            Files.createDirectories(path.getParent());
            Files.write(path, new byte[] { 1 });
            var file = new StoredFile(path.toUri(), "file.txt", "a".repeat(64),
                    new FileMetadata(1, "text/plain", "\"tag\"", null, null));
            assertThatThrownBy(() -> storage.metadata(file)).isInstanceOf(IOException.class)
                .hasMessage("Not a completed file storage path");
        }
    }

    @Test
    void rejectsMalformedStorageKeysBeforeResolvingPaths() throws Exception {
        var storage = new LocalFileStorage(root);
        for (String key : new String[] { null, "invalid", "a/b", "../escape", "a".repeat(64) + "/invalid" }) {
            assertThatThrownBy(() -> storage.find(key, 0, "a".repeat(64), "text/plain", "file.txt"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid storage key");
        }
    }

}
