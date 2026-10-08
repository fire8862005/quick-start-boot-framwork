package quick.start.boot.core.upload;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/** 上传校验值工具，与服务实现和存储后端无关；调用方负责关闭输入流。 */
public final class UploadHashes {

    private UploadHashes() {
    }

    public static String sha256(InputStream input) throws IOException {
        return UploadIntegrity.hash(Objects.requireNonNull(input, "input"));
    }

}
