package quick.start.boot.orm.samples.mybatisplus;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 示例同步任务控制器。
 */
@RestController
@RequestMapping("/tasks")
public class SyncTaskController {

    private final SyncTaskService syncTaskService;

    public SyncTaskController(SyncTaskService syncTaskService) {
        this.syncTaskService = syncTaskService;
    }

    @GetMapping("/bootstrap")
    public SyncTaskPo bootstrap() {
        return syncTaskService.bootstrap();
    }

    @GetMapping
    public List<SyncTaskPo> list() {
        return syncTaskService.findAll();
    }

}
