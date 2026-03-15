package quick.start.boot.json.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

import quick.start.boot.json.core.support.JsonMapperSettings;

/**
 * JSON 模块统一配置。
 */
@ConfigurationProperties(prefix = "quick.start.boot.json")
public class JsonModuleProperties extends JsonMapperSettings {
}
