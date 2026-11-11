package quick.start.boot.upload.s3;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import quick.start.boot.upload.UploadProperties;
import quick.start.boot.upload.UploadCleanupBatch;
import quick.start.boot.upload.StoredFile;
import org.springframework.http.HttpStatus;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.ChecksumType;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.ListPartsRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.UploadPartPresignRequest;

/** 本地只保存任务控制信息，文件分段由客户端直接发送到对象存储。 */
final class DefaultS3DirectUploadOperations implements S3DirectUploadOperations {

    private final quick.start.boot.upload.UploadCapacity capacity;

    private final S3Client client;

    private final S3Presigner presigner;

    private final DirectUploadRepository repository;

    private final S3UploadOptions options;

    private final UploadProperties limits;

    private final S3DirectUploadProperties direct;

    private final Clock clock;

    DefaultS3DirectUploadOperations(S3Client client, S3Presigner presigner, DirectUploadRepository repository,
            S3UploadOptions options, UploadProperties limits, S3DirectUploadProperties direct, Clock clock) {
        direct.validate(limits.idleTimeout());
        this.client = client;
        this.presigner = presigner;
        this.repository = repository;
        this.options = options;
        this.limits = limits;
        this.direct = direct;
        this.clock = clock;
        this.capacity = repository.capacity(limits.resources().limits());
    }

    @Override
    public Status init(String scope, Request request) throws IOException {
        repository.checkScope(scope);
        String scopeKey = DirectUploadRepository.scopeKey(scope);
        validateRequest(request);
        String id = UUID.randomUUID().toString().replace("-", "");
        // 和服务端模式隔离，直传对象不能命中完整文件 SHA-256 秒传。
        String key = (options.keyPrefix().isEmpty() ? "" : options.keyPrefix() + "/")
                + S3UploadProtocol.DIRECT_KEY_PREFIX + scopeKey + "/" + id;
        if (key.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > S3UploadProtocol.MAX_OBJECT_KEY_BYTES) {
            throw new IllegalArgumentException("Direct object key exceeds 1024 UTF-8 bytes");
        }
        long partSize = Math.max(options.partSize(), 1 + (request.fileSize() - 1) / S3UploadProtocol.MAX_PARTS);
        return capacity.admit(scope, id, 0, repository::usage, () -> repository.create(scope, id, session -> {
            String remoteId = call(() -> client
                .createMultipartUpload(CreateMultipartUploadRequest.builder()
                    .bucket(options.bucket())
                    .key(key)
                    .checksumAlgorithm(options.checksumAlgorithm().sdkAlgorithm())
                    .checksumType(ChecksumType.COMPOSITE)
                    .metadata(Map.of(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA, id))
                    .contentType(request.contentType())
                    .serverSideEncryption(options.encryption())
                    .ssekmsKeyId(options.kmsKeyId())
                    .build())
                .uploadId());
            if (remoteId == null || remoteId.isBlank()) {
                throw new IOException("S3 returned no direct multipart upload ID");
            }
            var task = new DirectUploadRepository.Task(remoteId, options.bucket(), key, request.fileSize(), partSize,
                    clock.millis(), options.checksumAlgorithm(), request.contentType(), request.fileName(), null);
            try {
                session.save(task);
            }
            catch (IOException ex) {
                try {
                    abortRemote(task);
                }
                catch (IOException failure) {
                    ex.addSuppressed(failure);
                }
                throw ex;
            }
            return view(id, task, List.of(), null);
        }));
    }

    private void validateRequest(Request request) {
        if (request == null) {
            throw new IllegalArgumentException("Direct upload request is required");
        }
        StoredFile.validateFileName(request.fileName());
        if (request.fileName().length() > limits.maxFileNameLength() || request.fileSize() <= 0
                || request.fileSize() > limits.maxFileSize().toBytes()
                || request.fileSize() > S3UploadProtocol.MAX_OBJECT_SIZE) {
            throw new IllegalArgumentException("Invalid direct upload request; empty files use server upload");
        }
    }

    @Override
    public Status status(String scope, String uploadId) throws IOException {
        return repository.locked(scope, uploadId, session -> {
            var task = require(session);
            StoredFile result = completed(uploadId, task);
            if (result != null) {
                if (!task.completed()) {
                    session.save(task.finish(clock.millis(), result.metadata()));
                }
                return view(uploadId, task, List.of(), result);
            }
            return view(uploadId, task, parts(task), null);
        });
    }

    @Override
    public PartUrl presignPart(String scope, String uploadId, int partNumber, String checksumHex) throws IOException {
        return repository.locked(scope, uploadId, session -> {
            var task = require(session);
            active(task);
            String checksum = task.checksumAlgorithm().fromHex(checksumHex);
            long size = task.partBytes(partNumber);
            var signed = call(() -> presigner.presignUploadPart(UploadPartPresignRequest.builder()
                .signatureDuration(direct.signatureDuration())
                .uploadPartRequest(task.checksumAlgorithm()
                    .apply(UploadPartRequest.builder()
                        .bucket(task.bucket())
                        .key(task.key())
                        .uploadId(task.remoteId())
                        .partNumber(partNumber)
                        .contentLength(size), checksum)
                    .build())
                .build()));
            try {
                var result = new PartUrl(signed.url().toURI(), signed.signedHeaders(), size, signed.expiration());
                session.save(task.touch(clock.millis()));
                return result;
            }
            catch (URISyntaxException ex) {
                throw new IOException("Invalid presigned upload URL", ex);
            }
        });
    }

    @Override
    public StoredFile complete(String scope, String uploadId) throws IOException {
        return repository.locked(scope, uploadId, session -> {
            var task = require(session);
            StoredFile recovered = completed(uploadId, task);
            if (recovered != null) {
                if (!task.completed()) {
                    session.save(task.finish(clock.millis(), recovered.metadata()));
                }
                return recovered;
            }
            active(task);
            List<Part> uploaded = parts(task);
            if (uploaded.size() != task.totalParts()) {
                throw new IllegalStateException("Direct parts incomplete");
            }
            var completion = new ArrayList<CompletedPart>();
            for (int i = 0; i < uploaded.size(); i++) {
                Part part = uploaded.get(i);
                validatePart(task, part, i + S3UploadProtocol.FIRST_PART_NUMBER);
                completion.add(task.checksumAlgorithm()
                    .apply(CompletedPart.builder().partNumber(part.partNumber()).eTag(part.eTag()), part.checksum())
                    .build());
            }
            var completionResult = call(() -> client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                .bucket(task.bucket())
                .key(task.key())
                .uploadId(task.remoteId())
                .multipartUpload(CompletedMultipartUpload.builder().parts(completion).build())
                .build()));
            StoredFile result = completed(uploadId, task, completionResult.versionId());
            if (result == null) {
                throw new IOException("Completed direct object not found; retry completion to recover");
            }
            session.save(task.finish(clock.millis(), result.metadata()));
            return result;
        });
    }

    private void validatePart(DirectUploadRepository.Task task, Part part, int number) throws IOException {
        if (part.partNumber() != number || part.size() != task.partBytes(number) || part.eTag() == null
                || part.eTag().isBlank() || !task.checksumAlgorithm().valid(part.checksum())) {
            throw new IOException("S3 direct part size, order, ETag or " + task.checksumAlgorithm()
                    + " checksum mismatch; backend must return the configured checksum in ListParts");
        }
    }

    @Override
    public void abort(String scope, String uploadId) throws IOException {
        repository.locked(scope, uploadId, session -> {
            var task = session.find();
            if (task != null) {
                task = require(session);
                StoredFile result = completed(uploadId, task);
                if (result != null) {
                    if (!task.completed()) {
                        session.save(task.finish(clock.millis(), result.metadata()));
                    }
                    throw new IllegalStateException("Cannot abort a completed direct upload");
                }
                abortRemote(task);
                session.remove();
            }
            return null;
        });
    }

    @Override
    public int cleanExpired(String scope) throws IOException {
        return UploadCleanupBatch.clean(repository.ids(scope), id -> repository.locked(scope, id, this::cleanExpired));
    }

    @Override
    public int cleanExpired() throws IOException {
        return repository.cleanAll(this::cleanExpired);
    }

    private int cleanExpired(DirectUploadRepository.Session session) throws IOException {
        var task = session.find();
        if (task == null || task.completed() || !expired(task)) {
            return 0;
        }
        task = require(session);
        StoredFile result = completed(session.uploadId(), task);
        if (result != null) {
            session.save(task.finish(clock.millis(), result.metadata()));
            return 0;
        }
        abortRemote(task);
        session.remove();
        return 1;
    }

    private DirectUploadRepository.Task require(DirectUploadRepository.Session session) throws IOException {
        var task = session.require();
        String prefix = (options.keyPrefix().isEmpty() ? "" : options.keyPrefix() + "/")
                + S3UploadProtocol.DIRECT_KEY_PREFIX;
        if (!task.bucket().equals(options.bucket()) || !task.key().startsWith(prefix)) {
            throw new IOException("Direct backend configuration changed; use the original bucket and key-prefix");
        }
        return task;
    }

    private boolean expired(DirectUploadRepository.Task task) {
        return clock.millis() - task.touched() >= limits.idleTimeout().toMillis();
    }

    private void active(DirectUploadRepository.Task task) {
        if (task.completed() || expired(task)) {
            throw new IllegalStateException("Direct upload is completed or expired");
        }
    }

    private StoredFile completed(String id, DirectUploadRepository.Task task) throws IOException {
        return completed(id, task, task.completedMetadata() == null ? null : task.completedMetadata().versionId());
    }

    private StoredFile completed(String id, DirectUploadRepository.Task task, String versionId) throws IOException {
        try {
            var head = client.headObject(HeadObjectRequest.builder()
                .bucket(task.bucket())
                .key(task.key())
                .versionId("null".equals(versionId) ? null : versionId)
                .build());
            validateCompleted(head, id, task, versionId);
            var snapshot = S3FileStorage.representation(head, task.contentType());
            if (task.completedMetadata() != null && !snapshot.equals(task.completedMetadata())) {
                throw new IOException("Completed direct object representation changed");
            }
            return new StoredFile(new URI(S3UploadProtocol.LOCATION_SCHEME, task.bucket(), "/" + task.key(), null),
                    task.fileName(), null, snapshot);
        }
        catch (S3Exception ex) {
            if (S3UploadProtocol.isMissingObject(ex)) {
                if (task.completed()) {
                    throw new IOException("Completed direct object is missing", ex);
                }
                return null;
            }
            throw new IOException("Direct object lookup failed", ex);
        }
        catch (SdkException | URISyntaxException ex) {
            throw new IOException("Direct object lookup failed", ex);
        }
    }

    private void validateCompleted(software.amazon.awssdk.services.s3.model.HeadObjectResponse head, String id,
            DirectUploadRepository.Task task, String versionId) throws IOException {
        if (head.contentLength() == null || head.contentLength() != task.size()
                || !id.equals(head.metadata().get(S3UploadProtocol.DIRECT_UPLOAD_ID_METADATA))
                || (versionId != null && !"null".equals(versionId) && !versionId.equals(head.versionId()))) {
            throw new IOException("Direct object size or upload identity mismatch");
        }
    }

    private List<Part> parts(DirectUploadRepository.Task task) throws IOException {
        var parts = new ArrayList<Part>();
        Integer marker = null;
        do {
            Integer current = marker;
            var response = call(() -> client.listParts(ListPartsRequest.builder()
                .bucket(task.bucket())
                .key(task.key())
                .uploadId(task.remoteId())
                .partNumberMarker(current)
                .maxParts(S3UploadProtocol.LIST_PARTS_PAGE_SIZE)
                .build()));
            appendParts(parts, response.parts(), task.checksumAlgorithm());
            if (parts.size() > task.totalParts()) {
                throw new IOException("Too many direct parts");
            }
            marker = Boolean.TRUE.equals(response.isTruncated()) ? response.nextPartNumberMarker() : null;
            validateMarker(marker, current, Boolean.TRUE.equals(response.isTruncated()));
        }
        while (marker != null);
        return parts;
    }

    private void appendParts(List<Part> parts, List<software.amazon.awssdk.services.s3.model.Part> page,
            S3ChecksumAlgorithm algorithm) throws IOException {
        for (var part : page) {
            if (part.partNumber() == null || part.size() == null) {
                throw new IOException("Invalid S3 direct part metadata");
            }
            parts.add(new Part(part.partNumber(), part.size(), part.eTag(), algorithm.read(part), algorithm));
        }
    }

    private void validateMarker(Integer marker, Integer current, boolean truncated) throws IOException {
        if (marker != null && (marker > S3UploadProtocol.MAX_PARTS || marker <= (current == null ? 0 : current))) {
            throw new IOException("S3 direct part pagination did not advance");
        }
        if (truncated && marker == null) {
            throw new IOException("Missing S3 direct part pagination marker");
        }
    }

    private void abortRemote(DirectUploadRepository.Task task) throws IOException {
        try {
            client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                .bucket(task.bucket())
                .key(task.key())
                .uploadId(task.remoteId())
                .build());
        }
        catch (S3Exception ex) {
            if (ex.statusCode() != HttpStatus.NOT_FOUND.value() || ex.awsErrorDetails() == null
                    || !S3UploadProtocol.NO_SUCH_UPLOAD.equals(ex.awsErrorDetails().errorCode())) {
                throw new IOException("Direct abort failed; task retained for retry", ex);
            }
        }
        catch (SdkException ex) {
            throw new IOException("Direct abort failed; task retained for retry", ex);
        }
    }

    private static Status view(String id, DirectUploadRepository.Task task, List<Part> parts, StoredFile result) {
        return new Status(id, task.size(), task.partSize(), task.totalParts(), parts, result, task.checksumAlgorithm(),
                task.contentType());
    }

    private static <T> T call(java.util.function.Supplier<T> operation) throws IOException {
        try {
            return operation.get();
        }
        catch (SdkException ex) {
            throw new IOException("S3 direct operation failed; retry using the same upload ID", ex);
        }
    }

}
