package quick.start.boot.upload.s3;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.zip.CRC32;
import java.util.zip.CRC32C;
import java.util.zip.Checksum;
import software.amazon.awssdk.services.s3.model.ChecksumAlgorithm;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.Part;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.model.UploadPartResponse;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;

/** 支持 S3 分段组合校验的算法；CRC 用于传输检错，不提供密码学抗碰撞保证。 */
public enum S3ChecksumAlgorithm {

    SHA256(ChecksumAlgorithm.SHA256, 32, "SHA-256"), SHA1(ChecksumAlgorithm.SHA1, 20, "SHA-1"),
    CRC32(ChecksumAlgorithm.CRC32, Integer.BYTES, null), CRC32C(ChecksumAlgorithm.CRC32_C, Integer.BYTES, null);

    private static final int BUFFER_BYTES = 8192;

    private static final int HEX_CHARACTERS_PER_BYTE = 2;

    private final ChecksumAlgorithm sdkAlgorithm;

    private final int bytes;

    private final String digestName;

    S3ChecksumAlgorithm(ChecksumAlgorithm sdkAlgorithm, int bytes, String digestName) {
        this.sdkAlgorithm = sdkAlgorithm;
        this.bytes = bytes;
        this.digestName = digestName;
    }

    ChecksumAlgorithm sdkAlgorithm() {
        return sdkAlgorithm;
    }

    String fromHex(String hex) {
        if (hex != null && hex.length() == bytes * HEX_CHARACTERS_PER_BYTE) {
            try {
                return Base64.getEncoder().encodeToString(HexFormat.of().parseHex(hex));
            }
            catch (IllegalArgumentException ex) {
                // 统一给出所选算法的输入要求。
            }
        }
        throw new IllegalArgumentException(
                "Expected a " + (bytes * HEX_CHARACTERS_PER_BYTE) + "-character " + name() + " part checksum");
    }

    boolean valid(String value) {
        try {
            return value != null && Base64.getDecoder().decode(value).length == bytes;
        }
        catch (IllegalArgumentException ex) {
            return false;
        }
    }

    String calculate(InputStream input) throws IOException {
        MessageDigest digest = null;
        Checksum crc = null;
        if (digestName != null) {
            try {
                digest = MessageDigest.getInstance(digestName);
            }
            catch (NoSuchAlgorithmException ex) {
                throw new IllegalStateException("Missing JDK digest algorithm", ex);
            }
        }
        else {
            crc = this == CRC32 ? new CRC32() : new CRC32C();
        }
        byte[] buffer = new byte[BUFFER_BYTES];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (digest != null) {
                digest.update(buffer, 0, count);
            }
            else {
                crc.update(buffer, 0, count);
            }
        }
        byte[] value = digest != null ? digest.digest()
                : ByteBuffer.allocate(Integer.BYTES).putInt((int) crc.getValue()).array();
        return Base64.getEncoder().encodeToString(value);
    }

    UploadPartRequest.Builder apply(UploadPartRequest.Builder builder, String value) {
        return switch (this) {
            case SHA256 -> builder.checksumSHA256(value);
            case SHA1 -> builder.checksumSHA1(value);
            case CRC32 -> builder.checksumCRC32(value);
            case CRC32C -> builder.checksumCRC32C(value);
        };
    }

    PutObjectRequest.Builder apply(PutObjectRequest.Builder builder, String value) {
        return switch (this) {
            case SHA256 -> builder.checksumSHA256(value);
            case SHA1 -> builder.checksumSHA1(value);
            case CRC32 -> builder.checksumCRC32(value);
            case CRC32C -> builder.checksumCRC32C(value);
        };
    }

    CompletedPart.Builder apply(CompletedPart.Builder builder, String value) {
        return switch (this) {
            case SHA256 -> builder.checksumSHA256(value);
            case SHA1 -> builder.checksumSHA1(value);
            case CRC32 -> builder.checksumCRC32(value);
            case CRC32C -> builder.checksumCRC32C(value);
        };
    }

    String read(Part part) {
        return switch (this) {
            case SHA256 -> part.checksumSHA256();
            case SHA1 -> part.checksumSHA1();
            case CRC32 -> part.checksumCRC32();
            case CRC32C -> part.checksumCRC32C();
        };
    }

    String read(UploadPartResponse response) {
        return switch (this) {
            case SHA256 -> response.checksumSHA256();
            case SHA1 -> response.checksumSHA1();
            case CRC32 -> response.checksumCRC32();
            case CRC32C -> response.checksumCRC32C();
        };
    }

    String read(PutObjectResponse response) {
        return switch (this) {
            case SHA256 -> response.checksumSHA256();
            case SHA1 -> response.checksumSHA1();
            case CRC32 -> response.checksumCRC32();
            case CRC32C -> response.checksumCRC32C();
        };
    }

}
