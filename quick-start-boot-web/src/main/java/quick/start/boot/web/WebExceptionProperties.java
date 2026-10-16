package quick.start.boot.web;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("quick.start.boot.web.exception-handling")
public class WebExceptionProperties {

    /** 是否启用 MVC 统一异常处理，默认关闭，应用显式选择接入。 */
    private boolean enabled;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

}
