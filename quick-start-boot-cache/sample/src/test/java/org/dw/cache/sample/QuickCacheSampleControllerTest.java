package org.dw.cache.sample;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.dw.cache.sample.service.SampleCacheEventStore;
import org.dw.cache.sample.service.SampleStockRepository;
import org.dw.cache.sample.service.SampleUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * QuickCache Sample 控制器测试。
 * <p>
 * 直接验证 Sample 暴露给使用者的 HTTP 接口，而不是只停留在 service 层单测。
 */
@SpringBootTest(classes = QuickCacheSampleApplication.class)
@AutoConfigureMockMvc
@ActiveProfiles("local")
class QuickCacheSampleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SampleUserRepository sampleUserRepository;

    @Autowired
    private SampleStockRepository sampleStockRepository;

    @Autowired
    private SampleCacheEventStore sampleCacheEventStore;

    @BeforeEach
    void setUp() {
        sampleUserRepository.resetForTest();
        sampleStockRepository.resetForTest();
        sampleCacheEventStore.clear();
    }

    @Test
    void shouldExposeSummaryAndAnnotationCacheEndpoints() throws Exception {
        mockMvc.perform(get("/sample/cache/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sampleName").value("quick-cache-sample"))
                .andExpect(jsonPath("$.policies[0]").value("default"));

        mockMvc.perform(get("/sample/cache/users/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("alice"));

        mockMvc.perform(get("/sample/cache/users/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        MvcResult asyncResult = mockMvc.perform(get("/sample/cache/users/1/async"))
                .andExpect(status().isOk())
                .andReturn();

        mockMvc.perform(asyncDispatch(asyncResult))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));

        mockMvc.perform(post("/sample/cache/users/10").param("name", "zora"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.name").value("zora"));

        mockMvc.perform(delete("/sample/cache/users/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(10));
    }

    @Test
    void shouldExposeGatewayAndEventEndpoints() throws Exception {
        mockMvc.perform(get("/sample/cache/stocks/1001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skuId").value(1001))
                .andExpect(jsonPath("$.stock").value(18));

        mockMvc.perform(get("/sample/cache/stocks/1001/peek"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skuId").value(1001));

        mockMvc.perform(post("/sample/cache/stocks/1001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"stock":66}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(66));

        mockMvc.perform(delete("/sample/cache/stocks/1001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skuId").value(1001));

        mockMvc.perform(get("/sample/cache/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(delete("/sample/cache/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("已清空最近缓存事件记录"));
    }
}
