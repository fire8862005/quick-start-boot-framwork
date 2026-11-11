package quick.start.boot.upload;

import java.io.IOException;
import java.io.InputStream;

/**
 * 业务统一上传入口。本地和远端存储具有相同的生命周期、校验及结果语义。 scope 由服务端统一生成，例如 user:7 或固定业务范围 app，不接受客户端随意指定；格式见
 * {@link UploadScopePolicy#requireValid(String)}， 固定范围可配置 scope.allowed 白名单，动态范围可提供
 * UploadScopePolicy Bean。调用方负责关闭输入流，上传分片从 1 编号。
 */
public interface UploadOperations {

    int FIRST_CHUNK_NUMBER = 1;

    UploadStatus init(String scope, UploadRequest request) throws IOException;

    UploadStatus status(String scope, String uploadId) throws IOException;

    void uploadChunk(String scope, String uploadId, int chunkNo, InputStream input, String expectedHash)
            throws IOException;

    /** 幂等完成上传；存储定位信息不代表下载授权。 */
    StoredFile complete(String scope, String uploadId) throws IOException;

    /** 按闲置期限作废任务并清理分片及临时文件；失败保留记录供重试，不删除完成文件，保留锁文件。 */
    int cleanExpired(String scope) throws IOException;

    /** 后台管理入口：自动发现全部范围的过期任务，不依赖当前用户或范围授权；不向普通上传用户开放。 */
    int cleanExpired() throws IOException;

}
