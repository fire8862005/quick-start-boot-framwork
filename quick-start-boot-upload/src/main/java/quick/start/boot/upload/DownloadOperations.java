package quick.start.boot.upload;

import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;

/** 各存储后端统一的下载入口；元数据、条件请求和区间传输不依赖上传任务。 */
public interface DownloadOperations {

    FileMetadata metadata(StoredFile file) throws IOException;

    DownloadResponse prepare(DownloadRequest request, HttpMethod method, HttpHeaders headers) throws IOException;

}
