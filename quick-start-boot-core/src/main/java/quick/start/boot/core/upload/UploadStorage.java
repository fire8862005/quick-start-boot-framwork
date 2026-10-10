package quick.start.boot.core.upload;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * 最终文件存储。key 由服务生成并包含权限范围；实现不得改变文件内容。 store 只接受已校验文件，成功返回前必须完整发布，失败不得使 find 返回半成品。 重复
 * store 使用同一 key；远端成功但响应丢失时，find 应能恢复完成结果。
 */
public interface UploadStorage {

    Optional<UploadedFile> find(String key, long fileSize, String sha256) throws IOException;

    default UploadedFile store(String key, Path verifiedFile, long fileSize, String sha256) throws IOException {
        return store(key, verifiedFile, fileSize, sha256, UploadContentTypes.DEFAULT);
    }

    UploadedFile store(String key, Path verifiedFile, long fileSize, String sha256, String contentType)
            throws IOException;

}
