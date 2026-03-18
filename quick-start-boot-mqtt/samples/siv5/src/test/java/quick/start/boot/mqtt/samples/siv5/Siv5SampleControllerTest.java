package quick.start.boot.mqtt.samples.siv5;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.dw.mqtt.api.gateway.MqttTransportClient;
import org.dw.mqtt.api.gateway.ProtocolGateway;
import org.dw.mqtt.dispatch.MqttTransportLifecycle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class Siv5SampleControllerTest {

    private ProtocolGateway protocolGateway;
    private MqttTransportClient mqttTransportClient;
    private MqttTransportLifecycle mqttTransportLifecycle;
    private Siv5SampleStateStore stateStore;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        protocolGateway = Mockito.mock(ProtocolGateway.class);
        mqttTransportClient = Mockito.mock(MqttTransportClient.class);
        mqttTransportLifecycle = Mockito.mock(MqttTransportLifecycle.class);
        stateStore = Mockito.mock(Siv5SampleStateStore.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                new Siv5SampleController(protocolGateway, mqttTransportClient, mqttTransportLifecycle, stateStore))
                .build();
    }

    @Test
    void shouldExposeSummaryAndStateEndpoints() throws Exception {
        when(mqttTransportLifecycle.isRunning()).thenReturn(false);
        when(stateStore.receivedMessages()).thenReturn(List.of(
                new Siv5SampleStateStore.ReceivedMessage("dev-1", "hello", "sample/siv5/dev-1/up", 1, Map.of("traceId", "t1"), Instant.now())));
        when(stateStore.failures()).thenReturn(List.of(
                new Siv5SampleStateStore.FailureRecord("sample/siv5/dev-1/up", "ProtocolDecodeException", "ERR", "PROTOCOL", "payload too large", Instant.now())));

        mockMvc.perform(get("/sample/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.autoStartup").value(false))
                .andExpect(jsonPath("$.lifecycleRunning").value(false))
                .andExpect(jsonPath("$.receivedCount").value(1))
                .andExpect(jsonPath("$.failureCount").value(1));

        mockMvc.perform(get("/sample/received"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].properties.traceId").value("t1"));

        mockMvc.perform(get("/sample/failures"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].failureType").value("ProtocolDecodeException"));

        mockMvc.perform(delete("/sample/state"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("已清空 sample 的接收与失败缓存"));
        verify(stateStore).clear();
    }

    @Test
    void shouldRejectSendBeforeLifecycleStarts() throws Exception {
        when(mqttTransportLifecycle.isRunning()).thenReturn(false);

        assertThatThrownBy(() -> mockMvc.perform(
                post("/sample/protocol/send").param("deviceId", "dev-1").param("body", "hello")))
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("/sample/lifecycle/start");
    }

    @Test
    void shouldHandleLifecycleAndSendEndpoints() throws Exception {
        when(mqttTransportLifecycle.isRunning()).thenReturn(true);
        doNothing().when(mqttTransportLifecycle).start();
        doNothing().when(mqttTransportLifecycle).stop();

        mockMvc.perform(post("/sample/lifecycle/start"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(true));
        verify(mqttTransportLifecycle).start();

        mockMvc.perform(post("/sample/protocol/send").param("deviceId", "dev-1").param("body", "hello"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topic").value("sample/siv5/dev-1/up"));
        verify(protocolGateway).send(any());

        mockMvc.perform(post("/sample/raw/send").param("deviceId", "dev-1").param("body", "hello"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topic").value("sample/siv5/dev-1/up"));
        verify(mqttTransportClient).publish(any());

        mockMvc.perform(post("/sample/raw/send-oversize"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payloadSize").exists());

        mockMvc.perform(post("/sample/lifecycle/stop"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.running").value(true));
        verify(mqttTransportLifecycle).stop();
    }
}
