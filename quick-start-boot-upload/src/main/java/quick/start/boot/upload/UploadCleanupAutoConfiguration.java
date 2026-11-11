package quick.start.boot.upload;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** 使用独立线程执行过期清理，关闭应用时一并释放。 */
@AutoConfiguration(after = UploadAutoConfiguration.class)
@ConditionalOnProperty(prefix = "quick.start.boot.upload.cleanup", name = "enabled", havingValue = "true")
@ConditionalOnBean(UploadOperations.class)
@EnableScheduling
public class UploadCleanupAutoConfiguration {

    @Bean
    ThreadPoolTaskScheduler uploadCleanupTaskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("upload-cleanup-");
        scheduler.setDaemon(true);
        return scheduler;
    }

}
