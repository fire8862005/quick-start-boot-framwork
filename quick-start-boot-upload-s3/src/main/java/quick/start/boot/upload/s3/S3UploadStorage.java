package quick.start.boot.upload.s3;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import quick.start.boot.core.upload.UploadStorage;
import quick.start.boot.core.upload.UploadedFile;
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
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;

/** 已校验文件通过 S3 multipart 发布；生命周期及 S3Client 关闭由应用管理。 */
final class S3UploadStorage implements UploadStorage {

    private final S3Client client;

    private final S3UploadOptions options;

    S3UploadStorage(S3Client client, S3UploadOptions options) {
        this.client = Objects.requireNonNull(client, "client");
        this.options = Objects.requireNonNull(options, "options");
    }

    @Override
    public Optional<UploadedFile> find(String key, long size, String hash) throws IOException {
        String objectKey = objectKey(key);
        try {
            var head = client.headObject(HeadObjectRequest.builder().bucket(options.bucket()).key(objectKey).build());
            if (head.contentLength() == null || head.contentLength() != size
                    || !hash.equals(head.metadata().get(S3UploadProtocol.HASH_METADATA))) {
                throw new IOException("S3 object size or SHA-256 metadata mismatch");
            }
            return Optional.of(result(objectKey, size, hash));
        }
        catch (S3Exception ex) {
            // 只有明确的不存在可以触发新上传；权限、限流和网络错误不能按秒传未命中处理。
            if (ex.statusCode() == HttpStatus.NOT_FOUND.value() && (ex.awsErrorDetails() == null
                    || !S3UploadProtocol.NO_SUCH_BUCKET.equals(ex.awsErrorDetails().errorCode()))) {
                return Optional.empty();
            }
            throw new IOException("S3 lookup failed", ex);
        }
        catch (SdkException ex) {
            throw new IOException("S3 lookup failed", ex);
        }
    }

    @Override
    public UploadedFile store(String key, Path file, long size, String hash) throws IOException {
        String objectKey = objectKey(key);
        if (Files.size(file) != size || size < 0 || size > S3UploadProtocol.MAX_OBJECT_SIZE || hash == null
                || !hash.matches(S3UploadProtocol.LOWERCASE_SHA256_HEX_PATTERN)) {
            throw new IllegalArgumentException("Invalid verified file metadata");
        }
        long count = size == 0 ? 0 : 1 + (size - 1) / options.partSize();
        if (count > S3UploadProtocol.MAX_PARTS) {
            throw new IllegalArgumentException("S3 upload exceeds 10000 parts; increase partSize");
        }
        UploadedFile storedFile = result(objectKey, size, hash);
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
                        .contentType(S3UploadProtocol.CONTENT_TYPE)
                        .serverSideEncryption(options.encryption())
                        .ssekmsKeyId(options.kmsKeyId()), checksum)
                    .build(), RequestBody.empty());
                verifyChecksum(checksum, options.checksumAlgorithm().read(response));
                return storedFile;
            }
            uploadId = client
                .createMultipartUpload(CreateMultipartUploadRequest.builder()
                    .bucket(options.bucket())
                    .key(objectKey)
                    .metadata(Map.of(S3UploadProtocol.HASH_METADATA, hash))
                    .contentType(S3UploadProtocol.CONTENT_TYPE)
                    .checksumAlgorithm(options.checksumAlgorithm().sdkAlgorithm())
                    .checksumType(ChecksumType.COMPOSITE)
                    .serverSideEncryption(options.encryption())
                    .ssekmsKeyId(options.kmsKeyId())
                    .build())
                .uploadId();
            if (uploadId == null || uploadId.isBlank()) {
                throw new IOException("S3 returned no multipart upload ID");
            }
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
            client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                .bucket(options.bucket())
                .key(objectKey)
                .uploadId(uploadId)
                .multipartUpload(CompletedMultipartUpload.builder().parts(parts).build())
                .build());
            return storedFile;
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

    private UploadedFile result(String key, long size, String hash) throws IOException {
        try {
            return new UploadedFile(new URI(S3UploadProtocol.LOCATION_SCHEME, options.bucket(), "/" + key, null), size,
                    hash);
        }
        catch (URISyntaxException ex) {
            throw new IOException("Invalid S3 location", ex);
        }
    }

}
