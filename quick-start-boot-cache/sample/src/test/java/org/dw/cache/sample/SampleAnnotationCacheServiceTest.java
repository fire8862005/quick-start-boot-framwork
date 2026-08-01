package org.dw.cache.sample;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.cache.sample.model.SampleUserProfile;
import org.dw.cache.sample.service.SampleAnnotationCacheService;
import org.dw.cache.sample.service.SampleUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(classes = QuickCacheSampleApplication.class)
@ActiveProfiles("local")
class SampleAnnotationCacheServiceTest {

    @Autowired
    private SampleAnnotationCacheService sampleAnnotationCacheService;

    @Autowired
    private SampleUserRepository sampleUserRepository;

    @BeforeEach
    void setUp() {
        sampleUserRepository.resetForTest();
    }

    @Test
    void shouldHitCacheOnRepeatedSyncRead() {
        SampleUserProfile first = sampleAnnotationCacheService.findUser(1L);
        SampleUserProfile second = sampleAnnotationCacheService.findUser(1L);

        assertThat(first).isNotNull();
        assertThat(second).isNotNull();
        assertThat(sampleUserRepository.stats().get("syncLoadCount")).isEqualTo(1);
    }

    @Test
    void shouldHitCacheOnRepeatedAsyncRead() {
        SampleUserProfile first = sampleAnnotationCacheService.findUserAsync(2L).toCompletableFuture().join();
        SampleUserProfile second = sampleAnnotationCacheService.findUserAsync(2L).toCompletableFuture().join();

        assertThat(first).isNotNull();
        assertThat(second).isNotNull();
        assertThat(sampleUserRepository.stats().get("asyncLoadCount")).isEqualTo(1);
    }

}
