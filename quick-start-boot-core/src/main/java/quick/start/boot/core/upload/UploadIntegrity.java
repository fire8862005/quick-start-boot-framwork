package quick.start.boot.core.upload;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/** 分片暂存、流式合并和校验；不决定任务生命周期或最终存储后端。 */
final class UploadIntegrity {

    private final int bufferSize;

    UploadIntegrity(int bufferSize) {
        this.bufferSize = bufferSize;
    }

    void writeChunk(LocalUploadRepository.Session session, UploadTask task, int number, InputStream input,
            String expectedHash) throws IOException {
        Path temporary = session.path(UploadPaths.CHUNK_TEMP);
        try {
            MessageDigest sha = digest();
            try (OutputStream output = Files.newOutputStream(temporary)) {
                copy(input, output, sha, task.chunkBytes(number));
            }
            if (expectedHash != null && !expectedHash.equals(HexFormat.of().formatHex(sha.digest()))) {
                throw new IllegalArgumentException("Chunk SHA-256 mismatch");
            }
            UploadPaths.publish(temporary, session.chunk(number));
        }
        finally {
            Files.deleteIfExists(temporary);
        }
    }

    Path merge(LocalUploadRepository.Session session, UploadTask task) throws IOException {
        if (session.uploadedChunks(task).size() != task.totalChunks()) {
            throw new IllegalStateException("Chunks incomplete");
        }
        Path merging = session.path(UploadPaths.MERGING);
        try {
            MessageDigest sha = digest();
            try (OutputStream output = Files.newOutputStream(merging)) {
                for (int i = UploadOperations.FIRST_CHUNK_NUMBER; i <= task.totalChunks(); i++) {
                    try (InputStream input = Files.newInputStream(session.chunk(i))) {
                        copy(input, output, sha, task.chunkBytes(i));
                    }
                }
            }
            if (Files.size(merging) != task.fileSize()
                    || !task.fileHash().equals(HexFormat.of().formatHex(sha.digest()))) {
                throw new IllegalArgumentException("File size or SHA-256 mismatch");
            }
            return merging;
        }
        catch (IOException | RuntimeException ex) {
            Files.deleteIfExists(merging);
            throw ex;
        }
    }

    private void copy(InputStream input, OutputStream output, MessageDigest sha, long expected) throws IOException {
        byte[] buffer = new byte[bufferSize];
        long count = 0;
        int read;
        while ((read = input.read(buffer, 0,
                expected - count >= buffer.length ? buffer.length : (int) (expected - count + 1))) != -1) {
            if (read > expected - count) {
                throw new IllegalArgumentException("Chunk exceeds expected size");
            }
            count += read;
            output.write(buffer, 0, read);
            sha.update(buffer, 0, read);
        }
        if (count != expected) {
            throw new IllegalArgumentException("Chunk size mismatch");
        }
    }

    static String hash(InputStream input) throws IOException {
        MessageDigest sha = digest();
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = input.read(buffer)) != -1) {
            sha.update(buffer, 0, read);
        }
        return HexFormat.of().formatHex(sha.digest());
    }

    static String key(String text) {
        return HexFormat.of().formatHex(digest().digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    static String validHash(String hash) {
        if (hash == null || !hash.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalArgumentException("Expected a 64-character SHA-256 hash");
        }
        return hash.toLowerCase(Locale.ROOT);
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

}
