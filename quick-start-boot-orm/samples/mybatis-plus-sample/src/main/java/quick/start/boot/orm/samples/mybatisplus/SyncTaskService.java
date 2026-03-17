package quick.start.boot.orm.samples.mybatisplus;

import java.util.List;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 示例同步任务服务。
 */
@Service
public class SyncTaskService {

    private final SyncTaskMapper syncTaskMapper;

    public SyncTaskService(SyncTaskMapper syncTaskMapper) {
        this.syncTaskMapper = syncTaskMapper;
    }

    @Transactional
    public SyncTaskPo bootstrap() {
        SyncTaskPo task = new SyncTaskPo();
        task.setBizType("SYNC");
        task.setStatus("PENDING");
        syncTaskMapper.insert(task);
        return syncTaskMapper.selectById(task.getId());
    }

    @Transactional(readOnly = true)
    public List<SyncTaskPo> findAll() {
        return syncTaskMapper.selectList(
                Wrappers.<SyncTaskPo>lambdaQuery().orderByAsc(SyncTaskPo::getId));
    }

}
