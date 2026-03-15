package org.dw.netty.common.json;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.dw.netty.common.message.Message;
import org.dw.netty.common.support.NettyProperties;
import org.junit.jupiter.api.Test;

import quick.start.boot.json.core.support.JsonSubtypeRegistrationService;

class NettyMessageJsonSubtypeRegistrarTest {

    @Test
    void shouldRegisterMessageSubtypeFromConfiguredPackage() throws Exception {
        NettyProperties properties = new NettyProperties();
        properties.setMessageScanBasePackage(TestPackageMessage.class.getPackageName());

        NettyMessageJsonSubtypeRegistrar registrar = new NettyMessageJsonSubtypeRegistrar(properties);
        ObjectMapper mapper = new ObjectMapper();
        new JsonSubtypeRegistrationService().register(mapper, java.util.List.of(registrar));

        TestPackageMessage message = (TestPackageMessage) mapper.readValue(
                "{\"messageType\":\"testPackageMessage\",\"id\":\"1\",\"timestamp\":2,\"traceId\":\"trace\"}",
                Message.class);

        assertThat(message.getId()).isEqualTo("1");
        assertThat(registrar.getNamedTypes())
                .anyMatch(namedType -> TestPackageMessage.class.equals(namedType.getType()));
    }

    @Test
    void shouldReturnEmptyWhenScanDisabled() {
        NettyProperties properties = new NettyProperties();
        properties.getJackson().setEnableMessageSubtypeScan(false);

        NettyMessageJsonSubtypeRegistrar registrar = new NettyMessageJsonSubtypeRegistrar(properties);

        assertThat(registrar.getNamedTypes()).isEmpty();
    }

    @JsonTypeName("testPackageMessage")
    public static class TestPackageMessage implements Message {

        private final String id;
        private final long timestamp;
        private final String traceId;

        public TestPackageMessage() {
            this("default", 0L, "trace");
        }

        public TestPackageMessage(String id, long timestamp, String traceId) {
            this.id = id;
            this.timestamp = timestamp;
            this.traceId = traceId;
        }

        @Override
        public String getTraceId() {
            return traceId;
        }

        @Override
        public String getId() {
            return id;
        }

        @Override
        public long getTimestamp() {
            return timestamp;
        }
    }
}
