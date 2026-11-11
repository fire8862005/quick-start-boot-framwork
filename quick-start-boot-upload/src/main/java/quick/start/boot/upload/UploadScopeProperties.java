package quick.start.boot.upload;

import java.util.List;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** 固定范围白名单；动态租户使用 UploadScopePolicy Bean，无需维护静态租户列表。 */
@ConfigurationProperties(prefix = "quick.start.boot.upload.scope")
public record UploadScopeProperties(@DefaultValue List<String> allowed) {

    public UploadScopeProperties {
        allowed = allowed.stream().map(UploadScopePolicy::requireValid).distinct().toList();
    }

    UploadScopePolicy policy() {
        Set<String> scopes = Set.copyOf(allowed);
        return scope -> {
            UploadScopePolicy.requireValid(scope);
            if (!scopes.isEmpty() && !scopes.contains(scope)) {
                throw new IllegalArgumentException("Upload scope is not in quick.start.boot.upload.scope.allowed");
            }
        };
    }

}
