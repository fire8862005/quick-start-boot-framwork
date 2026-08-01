package org.dw.cache.core.metadata;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.dw.cache.api.annotation.QuickCacheConfig;
import org.dw.cache.api.annotation.QuickCacheable;
import org.junit.jupiter.api.Test;

class CacheMetadataResolverTest {

    private final CacheMetadataResolver resolver = new CacheMetadataResolver();

    @Test
    void shouldResolveClassDefaultsAndAsyncValueType() throws Exception {
        Method method = DemoService.class.getDeclaredMethod("findUser", String.class);

        CacheOperationDescriptor descriptor = resolver.resolveCacheable(method);

        assertThat(descriptor.cacheName()).isEqualTo("user");
        assertThat(descriptor.policyName()).isEqualTo("short");
        assertThat(descriptor.returnStyle()).isEqualTo(CacheOperationDescriptor.ReturnStyle.COMPLETION_STAGE);
        assertThat(descriptor.valueType().type()).isEqualTo(String.class);
    }

    @QuickCacheConfig(cacheName = "user", policy = "short")
    static class DemoService {

        @QuickCacheable(key = "#id")
        CompletionStage<String> findUser(String id) {
            return CompletableFuture.completedFuture(id);
        }

    }

}
