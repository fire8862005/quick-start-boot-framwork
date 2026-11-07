package quick.start.boot.upload.s3;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.List;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import org.springframework.http.HttpStatus;
import quick.start.boot.upload.FileStorage;
import quick.start.boot.upload.StoredFile;
import quick.start.boot.upload.FileMetadata;
import quick.start.boot.upload.UploadContentTypes;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.ChecksumType;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;

/** 已校验文件通过 S3 multipart 发布；生命周期及 S3Client 关闭由应用管理。 */
final class S3FileStorage implements FileStorage {

    private final S3Client client;

    private final S3UploadOptions options;

    S3FileStorage(S3Client client, S3UploadOptions options) {
        this.client = Objects.requireNonNull(client, "client");
        this.options = Objects.requireNonNull(options, "options");
    }

    @Override
    public Optional<StoredFile> find(String key, long size, String hash, String contentType, String fileName)
            throws IOException {
        String objectKey = objectKey(key);
        try {
            var head = client.headObject(HeadObjectRequest.builder().bucket(options.bucket()).key(objectKey).build());
            if (head.contentLength() == null || head.contentLength() != size
                    || !hash.equals(head.metadata().get(S3UploadProtocol.HASH_METADATA))) {
                throw new IOException("S3 object size or SHA-256 metadata mismatch");
            }
            FileMetadata snapshot = representation(head, contentType);
            return Optional.of(result(objectKey, fileName, hash, snapshot));
        }
        catch (S3Exception ex) {
            // 只有明确的不存在可以触发新上传；权限、限流和网络错误不能按秒传未命中处理。
            if (S3UploadProtocol.isMissingObject(ex)) {
                return Optional.empty();
            }
            throw new IOException("S3 lookup failed", ex);
        }
        catch (SdkException ex) {
            throw new IOException("S3 lookup failed", ex);
        }
    }

    @Override
    public StoredFile store(String key, Path file, long size, String hash, String contentType, String fileName)
            throws IOException {
        StoredFile.validateFileName(fileName);
        String objectKey = objectKey(key);
        validateFile(file, size, hash);
        long count = size == 0 ? 0 : 1 + (size - 1) / options.partSize();
        if (count > S3UploadProtocol.MAX_PARTS) {
            throw new IllegalArgumentException("S3 upload exceeds 10000 parts; increase partSize");
        }
        String uploadId = null;
        try {
            if (size == 0) {
                String checksum;
                try (var input = Files.newInputStream(file)) {
                    checksum = options.checksumAlgorithm().calculate(input);
                }
                var response = client.putObject(options.checksumAlgorithm()
                    .apply(PutObjectRequest.builder()
                        .bucket(options.bucket())
                        .key(objectKey)
                        .metadata(Map.of(S3UploadProtocol.HASH_METADATA, hash))
                        .contentType(contentType)
                        .serverSideEncryption(options.encryption())
                        .ssekmsKeyId(options.kmsKeyId()), checksum)
                    .build(), RequestBody.empty());
                verifyChecksum(checksum, options.checksumAlgorithm().read(response));
                return published(objectKey, size, hash, contentType, fileName, response.versionId());
            }
            uploadId = client
                .createMultipartUpload(CreateMultipartUploadRequest.builder()
                    .bucket(options.bucket())
                    .key(objectKey)
                    .metadata(Map.of(S3UploadProtocol.HASH_METADATA, hash))
                    .contentType(contentType)
                    .checksumAlgorithm(options.checksumAlgorithm().sdkAlgorithm())
                    .checksumType(ChecksumType.COMPOSITE)
                    .serverSideEncryption(options.encryption())
                    .ssekmsKeyId(options.kmsKeyId())
                    .build())
                .uploadId();
            if (uploadId == null || uploadId.isBlank()) {
                throw new IOException("S3 returned no multipart upload ID");
            }
            var parts = uploadParts(objectKey, uploadId, file, size, count);
            var completed = client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                .bucket(options.bucket())
                .key(objectKey)
                .uploadId(uploadId)
                .multipartUpload(CompletedMultipartUpload.builder().parts(parts).build())
                .build());
            return published(objectKey, size, hash, contentType, fileName, completed.versionId());
        }
        catch (IOException | RuntimeException ex) {
            if (uploadId != null) {
                try {
                    client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                        .bucket(options.bucket())
                        .key(objectKey)
                        .uploadId(uploadId)
                        .build());
                }
                catch (RuntimeException abortFailure) {
                    ex.addSuppressed(abortFailure);
                }
            }
            throw new IOException("S3 upload failed; local chunks retained for retry", ex);
        }
    }

    private void validateFile(Path file, long size, String hash) throws IOException {
        if (Files.size(file) != size || size < 0 || size > S3UploadProtocol.MAX_OBJECT_SIZE || hash == null
                || !hash.matches(S3UploadProtocol.LOWERCASE_SHA256_HEX_PATTERN)) {
            throw new IllegalArgumentException("Invalid verified file metadata");
        }
    }

    private List<CompletedPart> uploadParts(String objectKey, String uploadId, Path file, long size, long count)
            throws IOException {
        var parts = new ArrayList<CompletedPart>();
        for (int number = S3UploadProtocol.FIRST_PART_NUMBER; number <= count; number++) {
            long offset = (number - 1L) * options.partSize();
            long length = Math.min(options.partSize(), size - offset);
            String checksum;
            try (var input = FileRange.open(file, offset, length)) {
                checksum = options.checksumAlgorithm().calculate(input);
            }
            var response = client.uploadPart(
                    options.checksumAlgorithm()
                        .apply(UploadPartRequest.builder()
                            .bucket(options.bucket())
                            .key(objectKey)
                            .uploadId(uploadId)
                            .partNumber(number)
                            .contentLength(length), checksum)
                        .build(),
                    RequestBody.fromContentProvider(() -> FileRange.open(file, offset, length), length,
                            S3UploadProtocol.CONTENT_TYPE));
            verifyChecksum(checksum, options.checksumAlgorithm().read(response));
            parts.add(options.checksumAlgorithm()
                .apply(CompletedPart.builder().partNumber(number).eTag(response.eTag()), checksum)
                .build());
        }
        return parts;
    }

    private String objectKey(String key) {
        if (key == null || !key.matches(S3UploadProtocol.SERVER_STORAGE_KEY_PATTERN)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        String result = (options.keyPrefix().isEmpty() ? "" : options.keyPrefix() + "/") + key;
        if (result.getBytes(StandardCharsets.UTF_8).length > S3UploadProtocol.MAX_OBJECT_KEY_BYTES) {
            throw new IllegalArgumentException("S3 object key exceeds 1024 bytes");
        }
        return result;
    }

    private void verifyChecksum(String expected, String actual) throws IOException {
        if (!expected.equals(actual)) {
            throw new IOException(
                    "S3 backend returned missing or mismatched " + options.checksumAlgorithm() + " checksum");
        }
    }

    private StoredFile published(String key, long size, String hash, String contentType, String fileName,
            String versionId) throws IOException {
        var head = client.headObject(HeadObjectRequest.builder()
            .bucket(options.bucket())
            .key(key)
            .versionId("null".equals(versionId) ? null : versionId)
            .build());
        if (head.contentLength() == null || head.contentLength() != size
                || !hash.equals(head.metadata().get(S3UploadProtocol.HASH_METADATA))
                || (versionId != null && !"null".equals(versionId) && !versionId.equals(head.versionId()))) {
            throw new IOException("Published S3 object metadata mismatch");
        }
        return result(key, fileName, hash, representation(head, contentType));
    }

    static FileMetadata representation(HeadObjectResponse head, String contentType) throws IOException {
        try {
            if (head.contentLength() == null || head.contentType() == null || !UploadContentTypes.normalize(contentType)
                .equals(UploadContentTypes.normalize(head.contentType()))) {
                throw new IOException("S3 completed object size or content type mismatch");
            }
            return new FileMetadata(head.contentLength(), head.contentType(), head.eTag(), head.lastModified(),
                    head.versionId());
        }
        catch (IllegalArgumentException exception) {
            throw new IOException("Invalid S3 completed object representation", exception);
        }
    }

    private StoredFile result(String key, String fileName, String hash, FileMetadata snapshot) throws IOException {
        try {
            return new StoredFile(new URI(S3UploadProtocol.LOCATION_SCHEME, options.bucket(), "/" + key, null),
                    fileName, hash, snapshot);
        }
        catch (URISyntaxException ex) {
            throw new IOException("Invalid S3 location", ex);
        }
    }

    @Override
    public FileMetadata metadata(StoredFile file) throws IOException {
        String key = objectKey(options, file.location());
        try {
            var head = client.headObject(
                    HeadObjectRequest.builder().bucket(options.bucket()).key(key).versionId(file.versionId()).build());
            if (file.sha256() != null && !file.sha256().equals(head.metadata().get(S3UploadProtocol.HASH_METADATA))) {
                throw new IOException("S3 completed object metadata changed or missing ETag");
            }
            FileMetadata current = representation(head, file.contentType());
            if (!current.equals(file.metadata())) {
                throw new IOException("S3 completed object representation changed");
            }
            return current;
        }
        catch (SdkException | IllegalArgumentException exception) {
            throw new IOException("S3 file metadata lookup failed", exception);
        }
    }

    @Override
    public InputStream open(StoredFile file, FileMetadata snapshot, long offset, long length) throws IOException {
        snapshot.validateRange(offset, length);
        if (!snapshot.equals(file.metadata())) {
            throw new IOException("Read snapshot differs from completed file");
        }
        if (length == 0) {
            if (!snapshot.equals(metadata(file))) {
                throw new IOException("S3 file changed before reading");
            }
            return InputStream.nullInputStream();
        }
        String key = objectKey(options, file.location());
        var request = GetObjectRequest.builder()
            .bucket(options.bucket())
            .key(key)
            .versionId(snapshot.versionId())
            .ifMatch(snapshot.eTag());
        String range = "bytes=" + offset + "-" + (offset + length - 1);
        request.range(range);
        try {
            var input = client.getObject(request.build());
            var response = input.response();
            if (!validRangeResponse(response, snapshot, offset, length)) {
                input.abort();
                throw new IOException("S3 read did not return the requested file version and range");
            }
            return rangeStream(input, length);
        }
        catch (SdkException exception) {
            throw new IOException("S3 file read failed", exception);
        }
    }

    private boolean validRangeResponse(GetObjectResponse response, FileMetadata snapshot, long offset, long length) {
        return response.contentLength() != null && response.contentLength() == length
                && snapshot.eTag().equals(response.eTag())
                && (snapshot.versionId() == null || snapshot.versionId().equals(response.versionId()))
                && ("bytes " + offset + "-" + (offset + length - 1) + "/" + snapshot.fileSize())
                    .equals(response.contentRange());
    }

    private InputStream rangeStream(ResponseInputStream<GetObjectResponse> input, long length) {
        // Apache HTTP 客户端的 close 可能排空剩余响应；客户端中断时直接 abort，避免继续下载大对象。
        return new java.io.FilterInputStream(input) {
            private long remaining = length;

            private long markedRemaining = length;

            @Override
            public synchronized void mark(int readLimit) {
                in.mark(readLimit);
                markedRemaining = remaining;
            }

            @Override
            public synchronized void reset() throws IOException {
                in.reset();
                remaining = markedRemaining;
            }

            @Override
            public int read() throws IOException {
                if (remaining == 0) {
                    return -1;
                }
                int value = in.read();
                if (value >= 0) {
                    remaining--;
                }
                return value;
            }

            @Override
            public int read(byte[] bytes, int start, int count) throws IOException {
                Objects.checkFromIndexSize(start, count, bytes.length);
                if (count == 0) {
                    return 0;
                }
                if (remaining == 0) {
                    return -1;
                }
                int read = in.read(bytes, start, (int) Math.min(count, remaining));
                if (read > 0) {
                    remaining -= read;
                }
                return read;
            }

            @Override
            public long skip(long count) throws IOException {
                long skipped = in.skip(Math.min(Math.max(count, 0), remaining));
                remaining -= skipped;
                return skipped;
            }

            @Override
            public void close() throws IOException {
                if (remaining > 0) {
                    input.abort();
                }
                else {
                    input.close();
                }
            }
        };
    }

    static String objectKey(S3UploadOptions options, URI location) {
        validateLocation(options, location);
        String prefix = options.keyPrefix().isEmpty() ? "" : options.keyPrefix() + "/";
        String key = location.getPath().substring(1);
        String tail = key.startsWith(prefix) ? key.substring(prefix.length()) : "";
        if (!tail.matches("(?:[0-9a-f]{64}/[0-9a-f]{64}|direct/[0-9a-f]{64}/[0-9a-f]{32})")) {
            throw new IllegalArgumentException("Not a completed S3 file storage key");
        }
        return key;
    }

    private static void validateLocation(S3UploadOptions options, URI location) {
        if (!S3UploadProtocol.LOCATION_SCHEME.equals(location.getScheme())
                || !options.bucket().equals(location.getAuthority()) || location.getQuery() != null
                || location.getFragment() != null || location.getPath() == null || location.getPath().length() <= 1) {
            throw new IllegalArgumentException("Expected a completed file in the configured S3 bucket");
        }
    }

}
