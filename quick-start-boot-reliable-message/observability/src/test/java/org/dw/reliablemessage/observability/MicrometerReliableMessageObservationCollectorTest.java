package org.dw.reliablemessage.observability;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;

import org.dw.observability.autoconfigure.QuickMdcSupport;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.model.ReliableMessageHeader;
import org.dw.reliablemessage.api.observability.ReliableMessageConsumeObservationContext;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationHandle;
import org.dw.reliablemessage.api.observability.ReliableMessageSendObservationContext;
import org.dw.reliablemessage.observability.support.ReliableMessageMdcKeys;
import org.dw.reliablemessage.observability.support.ReliableMessageMetricNames;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

/**
 * reliable-message 观测收集器测试。
 */
class MicrometerReliableMessageObservationCollectorTest {

    @Test
    void shouldRecordSendMetrics() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        MicrometerReliableMessageObservationCollector collector = new MicrometerReliableMessageObservationCollector(
                meterRegistry,
                ObservationRegistry.create(),
                new QuickMdcSupport(true),
                List.of()
        );

        ReliableMessageObservationHandle handle = collector.startSend(new ReliableMessageSendObservationContext(
                "sync", "kafka", "orderPaid", "demo-topic", "ORDER_PAID", "DEFAULT", "digest-1", "ORD-1"
        ));
        try (ReliableMessageObservationHandle.ObservationScope ignored = handle.openScope()) {
            assertThat(MDC.get(ReliableMessageMdcKeys.DIGEST)).isEqualTo("digest-1");
            assertThat(MDC.get(ReliableMessageMdcKeys.MESSAGE_KEY)).isEqualTo("ORD-1");
            handle.stop("success", "0", null);
        }

        assertThat(meterRegistry.get(ReliableMessageMetricNames.SEND_TOTAL).counter().count()).isEqualTo(1.0D);
        assertThat(meterRegistry.get(ReliableMessageMetricNames.SEND_DURATION).timer().count()).isEqualTo(1L);
        assertThat(MDC.get(ReliableMessageMdcKeys.DIGEST)).isNull();
    }

    @Test
    void shouldRecordConsumeMetricsAndMdc() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        MicrometerReliableMessageObservationCollector collector = new MicrometerReliableMessageObservationCollector(
                meterRegistry,
                ObservationRegistry.create(),
                new QuickMdcSupport(true),
                List.of()
        );
        ReliableMessageObservationHandle handle = collector.startConsume(new ReliableMessageConsumeObservationContext(
                "handler", "pulsar", "inventorySync", "listener-1", "persistent://public/default/demo", "inventory-sub"
        ));
        ReliableMessage<String> message = ReliableMessage.of("persistent://public/default/demo", "INVENTORY_SYNC", "DEFAULT", "ORD-2", "payload");
        message.setDigest("digest-2");
        message.setHeader(new ReliableMessageHeader("msg-2", "msg-2", "sample", "127.0.0.1", Instant.now()));

        handle.enrichMessage(message);
        try (ReliableMessageObservationHandle.ObservationScope ignored = handle.openScope()) {
            assertThat(MDC.get(ReliableMessageMdcKeys.DIGEST)).isEqualTo("digest-2");
            handle.stop("duplicate", "reliable-message.duplicate", null);
        }

        assertThat(meterRegistry.get(ReliableMessageMetricNames.CONSUME_TOTAL).counter().count()).isEqualTo(1.0D);
        assertThat(meterRegistry.get(ReliableMessageMetricNames.DUPLICATE_TOTAL).counter().count()).isEqualTo(1.0D);
        assertThat(MDC.get(ReliableMessageMdcKeys.DIGEST)).isNull();
    }

    @Test
    void shouldRecordParkedMetric() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        MicrometerReliableMessageObservationCollector collector = new MicrometerReliableMessageObservationCollector(
                meterRegistry,
                ObservationRegistry.create(),
                new QuickMdcSupport(true),
                List.of()
        );

        collector.recordParked("kafka", "demo-topic", "ORDER_PAID", "DEFAULT");

        assertThat(meterRegistry.get(ReliableMessageMetricNames.PARKED_TOTAL).counter().count()).isEqualTo(1.0D);
    }

    @Test
    void shouldRecordParkedDuplicateMetric() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        MicrometerReliableMessageObservationCollector collector = new MicrometerReliableMessageObservationCollector(
                meterRegistry,
                ObservationRegistry.create(),
                new QuickMdcSupport(true),
                List.of()
        );
        ReliableMessageObservationHandle handle = collector.startConsume(new ReliableMessageConsumeObservationContext(
                "handler", "kafka", "inventorySync", "listener-parked", "demo-topic", "inventory-group"
        ));
        ReliableMessage<String> message = ReliableMessage.of("demo-topic", "INVENTORY_SYNC", "DEFAULT", "ORD-3", "payload");
        message.setDigest("digest-3");
        message.setHeader(new ReliableMessageHeader("msg-3", "msg-3", "sample", "127.0.0.1", Instant.now()));

        handle.enrichMessage(message);
        try (ReliableMessageObservationHandle.ObservationScope ignored = handle.openScope()) {
            handle.stop("parked_duplicate", "reliable-message.parked", null);
        }

        assertThat(meterRegistry.get(ReliableMessageMetricNames.PARKED_DUPLICATE_TOTAL).counter().count()).isEqualTo(1.0D);
    }
}
