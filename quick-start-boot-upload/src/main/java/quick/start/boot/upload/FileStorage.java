package quick.start.boot.upload;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Optional;

/**
 * 最终文件存储。key 由服务生成并包含权限范围；实现不得改变文件内容。 store 只接受已校验文件，成功返回前必须完整发布，失败不得使 find 返回半成品。 重复
 * store 使用同一 key；远端成功但响应丢失时，find 应能恢复完成结果。
 */
public interface FileStorage {

    Optional<StoredFile> find(String key, long fileSize, String sha256, String contentType, String fileName)
            throws IOException;

    StoredFile store(String key, Path verifiedFile, long fileSize, String sha256, String contentType, String fileName)
            throws IOException;

    /** 校验完成记录所绑定的表示仍可用；发生替换时失败，不得静默接受新对象。 */
    FileMetadata metadata(StoredFile file) throws IOException;

    /** 打开与 snapshot 一致的字节区间；流最多返回 length 字节，由调用方关闭。 */
    InputStream open(StoredFile file, FileMetadata snapshot, long offset, long length) throws IOException;

}
