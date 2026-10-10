package quick.start.boot.core.upload;

import java.io.IOException;
import java.io.InputStream;

/**
 * 业务统一上传入口。本地和远端存储具有相同的生命周期、校验及结果语义。 scope 必须来自可信鉴权上下文；调用方负责关闭输入流，上传分片从 1 编号。
 */
public interface UploadOperations {

    int FIRST_CHUNK_NUMBER = 1;

    UploadStatus init(String scope, UploadRequest request) throws IOException;

    UploadStatus status(String scope, String uploadId) throws IOException;

    void uploadChunk(String scope, String uploadId, int chunkNo, InputStream input, String expectedHash)
            throws IOException;

    /** 幂等完成上传；存储定位信息不代表下载授权。 */
    UploadedFile complete(String scope, String uploadId) throws IOException;

    /** 按配置的闲置期限清理指定范围的未完成任务，不删除完成文件。 */
    int cleanExpired(String scope) throws IOException;

}
