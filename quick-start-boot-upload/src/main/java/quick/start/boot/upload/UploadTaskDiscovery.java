package quick.start.boot.upload;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;

/** 后台按持久化目录发现任务，不依赖原始业务范围及当前授权状态。 */
public final class UploadTaskDiscovery {

    private UploadTaskDiscovery() {
    }

    public static int clean(Path root, String idPattern, UploadCleanupBatch.TaskCleanup<Path> cleanup)
            throws IOException {
        UploadPaths.safe(root, root);
        return UploadCleanupBatch.clean(children(root, UploadPaths.ID_PATTERN), scope -> {
            UploadPaths.safe(root, scope);
            return UploadCleanupBatch.clean(children(scope, idPattern), task -> {
                UploadPaths.safe(root, task);
                if (!Files.isDirectory(task, LinkOption.NOFOLLOW_LINKS)) {
                    return 0;
                }
                return cleanup.clean(task);
            });
        });
    }

    private static List<Path> children(Path parent, String pattern) throws IOException {
        if (!Files.isDirectory(parent, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        try (var paths = Files.list(parent)) {
            return paths.filter(path -> path.getFileName().toString().matches(pattern)).toList();
        }
    }

}
