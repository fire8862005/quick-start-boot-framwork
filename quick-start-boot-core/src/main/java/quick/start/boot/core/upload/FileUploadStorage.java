package quick.start.boot.core.upload;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/** 本地最终文件存储。目录必须由服务独占，应用通过 UploadStorage 使用。 */
final class FileUploadStorage implements UploadStorage {

    private final Path root;

    FileUploadStorage(Path root) throws IOException {
        this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
        UploadPaths.safe(this.root, this.root);
        Files.createDirectories(this.root);
    }

    @Override
    public Optional<UploadedFile> find(String key, long size, String hash) throws IOException {
        Path path = target(key);
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) != size) {
            throw new IOException("Completed file size mismatch or invalid storage path");
        }
        return Optional.of(new UploadedFile(path.toUri(), size, hash));
    }

    @Override
    public UploadedFile store(String key, Path verifiedFile, long size, String hash, String contentType)
            throws IOException {
        Path target = target(key);
        Files.createDirectories(target.getParent());
        UploadPaths.publish(verifiedFile, target);
        return new UploadedFile(target.toUri(), size, hash);
    }

    private Path target(String key) throws IOException {
        if (key == null || !key.matches(UploadPaths.ID_PATTERN + "/" + UploadPaths.ID_PATTERN)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return UploadPaths.safe(root, root.resolve(key).resolve(UploadPaths.CONTENT));
    }

}
