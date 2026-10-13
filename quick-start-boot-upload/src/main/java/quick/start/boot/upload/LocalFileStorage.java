package quick.start.boot.upload;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

/** 本地完成文件的读写及路径约束集中封装，构造和只读访问不创建目录。 */
final class LocalFileStorage implements FileStorage {

    private final Path root;

    LocalFileStorage(Path root) throws IOException {
        this.root = root.toAbsolutePath().normalize();
        UploadPaths.safe(this.root, this.root);
    }

    @Override
    public Optional<StoredFile> find(String key, long size, String hash, String contentType, String fileName)
            throws IOException {
        Path path = target(key);
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        StoredFile file = new StoredFile(path.toUri(), fileName, hash, readMetadata(path, size, hash, contentType));
        return Optional.of(file);
    }

    @Override
    public StoredFile store(String key, Path verifiedFile, long size, String hash, String contentType, String fileName)
            throws IOException {
        Path target = target(key);
        Files.createDirectories(target.getParent());
        UploadPaths.publish(verifiedFile, target);
        return new StoredFile(target.toUri(), fileName, hash, readMetadata(target, size, hash, contentType));
    }

    @Override
    public FileMetadata metadata(StoredFile file) throws IOException {
        Path path = path(file);
        FileMetadata current = readMetadata(path, file.fileSize(), file.sha256(), file.contentType());
        if (!current.equals(file.metadata())) {
            throw new IOException("Completed file representation changed");
        }
        return current;
    }

    private FileMetadata readMetadata(Path path, long size, String hash, String contentType) throws IOException {
        var attributes = Files.readAttributes(path, java.nio.file.attribute.BasicFileAttributes.class,
                LinkOption.NOFOLLOW_LINKS);
        if (!attributes.isRegularFile()) {
            throw new IOException("Invalid completed storage file");
        }
        if (attributes.size() != size) {
            throw new IOException("Completed file size mismatch");
        }
        String version = hash + ":" + attributes.size() + ":" + attributes.lastModifiedTime() + ":"
                + attributes.fileKey();
        String tag = "\"" + UploadHashes.sha256(new ByteArrayInputStream(version.getBytes(StandardCharsets.UTF_8)))
                + "\"";
        return new FileMetadata(attributes.size(), contentType, tag, attributes.lastModifiedTime().toInstant(), null);
    }

    @Override
    public InputStream open(StoredFile file, FileMetadata snapshot, long offset, long length) throws IOException {
        snapshot.validateRange(offset, length);
        if (!snapshot.equals(metadata(file))) {
            throw new IOException("File changed after preparing download");
        }
        var channel = Files.newByteChannel(path(file), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
        try {
            if (!snapshot.equals(metadata(file))) {
                throw new IOException("File changed while opening download");
            }
            channel.position(offset);
            return new InputStream() {
                private long remaining = length;

                @Override
                public int read() throws IOException {
                    byte[] one = new byte[1];
                    return read(one, 0, 1) < 0 ? -1 : Byte.toUnsignedInt(one[0]);
                }

                @Override
                public int read(byte[] bytes, int start, int count) throws IOException {
                    java.util.Objects.checkFromIndexSize(start, count, bytes.length);
                    if (count == 0) {
                        return 0;
                    }
                    if (remaining == 0) {
                        return -1;
                    }
                    int read = channel.read(ByteBuffer.wrap(bytes, start, (int) Math.min(count, remaining)));
                    if (read >= 0) {
                        remaining -= read;
                    }
                    return read;
                }

                @Override
                public void close() throws IOException {
                    channel.close();
                }
            };
        }
        catch (IOException | RuntimeException exception) {
            channel.close();
            throw exception;
        }
    }

    private Path path(StoredFile file) throws IOException {
        if (!"file".equals(file.location().getScheme()) || file.sha256() == null || file.versionId() != null) {
            throw new IllegalArgumentException("Expected a completed local file");
        }
        Path path = Path.of(file.location()).toAbsolutePath().normalize();
        UploadPaths.safe(root, path);
        Path relative = root.relativize(path);
        if (relative.getNameCount() != 3 || !relative.getName(0).toString().matches(UploadPaths.ID_PATTERN)
                || !relative.getName(1).toString().matches(UploadPaths.ID_PATTERN)
                || !relative.getFileName().toString().equals(UploadPaths.CONTENT)) {
            throw new IOException("Not a completed file storage path");
        }
        return path;
    }

    private Path target(String key) throws IOException {
        if (key == null || !key.matches(UploadPaths.ID_PATTERN + "/" + UploadPaths.ID_PATTERN)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return UploadPaths.safe(root, root.resolve(key).resolve(UploadPaths.CONTENT));
    }

}
