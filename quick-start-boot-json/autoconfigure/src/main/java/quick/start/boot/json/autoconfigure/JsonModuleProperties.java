package quick.start.boot.json.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

import quick.start.boot.json.core.support.JsonMapperSettings;

/**
 * JSON 模块统一配置。
 * <p>
 * Spring Boot 场景下通过 `quick.start.boot.json.*` 绑定外部配置，
 * 底层字段直接复用 {@link JsonMapperSettings}，保证“配置文件默认值”和
 * “非 Spring 手工创建 ObjectMapper 时的默认值”始终一致。
 */
@ConfigurationProperties(prefix = "quick.start.boot.json")
public class JsonModuleProperties extends JsonMapperSettings {
}
