package quick.start.boot.upload.s3;

import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

/** S3 对象命名、分段大小及加密配置；连接、凭据、重试和超时由注入的 S3Client 配置。 */
record S3UploadOptions(String bucket, String keyPrefix, long partSize, ServerSideEncryption encryption, String kmsKeyId,
        S3ChecksumAlgorithm checksumAlgorithm) {

    public static final long MIN_PART_SIZE = S3UploadProtocol.MIN_PART_SIZE;

    public static final long MAX_PART_SIZE = S3UploadProtocol.MAX_PART_SIZE;

    public S3UploadOptions {
        if (checksumAlgorithm == null || bucket == null || bucket.isBlank() || keyPrefix == null
                || partSize < MIN_PART_SIZE || partSize > MAX_PART_SIZE
                || keyPrefix.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid bucket, prefix or S3 part size");
        }
        keyPrefix = keyPrefix.replaceAll("^/+|/+$", "");
        if (kmsKeyId != null && (kmsKeyId.isBlank() || encryption != ServerSideEncryption.AWS_KMS)) {
            throw new IllegalArgumentException("kmsKeyId requires AWS_KMS encryption");
        }
    }

    S3UploadOptions(String bucket, String keyPrefix, long partSize, ServerSideEncryption encryption, String kmsKeyId) {
        this(bucket, keyPrefix, partSize, encryption, kmsKeyId, S3ChecksumAlgorithm.SHA256);
    }

    public static S3UploadOptions defaults(String bucket) {
        return new S3UploadOptions(bucket, S3UploadProperties.DEFAULT_KEY_PREFIX,
                org.springframework.util.unit.DataSize.parse(S3UploadProperties.DEFAULT_PART_SIZE).toBytes(), null,
                null);
    }

}
