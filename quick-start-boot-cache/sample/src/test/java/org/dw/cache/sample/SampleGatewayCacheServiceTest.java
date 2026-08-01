package org.dw.cache.sample;

import static org.assertj.core.api.Assertions.assertThat;

import org.dw.cache.sample.model.SampleStockSnapshot;
import org.dw.cache.sample.service.SampleGatewayCacheService;
import org.dw.cache.sample.service.SampleStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(classes = QuickCacheSampleApplication.class)
@ActiveProfiles("local")
class SampleGatewayCacheServiceTest {

    @Autowired
    private SampleGatewayCacheService sampleGatewayCacheService;

    @Autowired
    private SampleStockRepository sampleStockRepository;

    @BeforeEach
    void setUp() {
        sampleStockRepository.resetForTest();
    }

    @Test
    void shouldUseGatewayCacheForRepeatedRead() {
        SampleStockSnapshot first = sampleGatewayCacheService.getOrLoadStock(1001L);
        SampleStockSnapshot second = sampleGatewayCacheService.getOrLoadStock(1001L);

        assertThat(first).isNotNull();
        assertThat(second).isNotNull();
        assertThat(sampleStockRepository.stats().get("loadCount")).isEqualTo(1);
    }

}
