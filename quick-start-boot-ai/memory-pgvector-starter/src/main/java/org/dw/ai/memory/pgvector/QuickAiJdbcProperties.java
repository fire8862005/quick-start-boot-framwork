package org.dw.ai.memory.pgvector;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JDBC 持久化相关配置。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "quick.ai.jdbc")
public class QuickAiJdbcProperties {

    /**
     * 是否自动初始化表结构。
     */
    private boolean initializeSchema = true;

}
