package org.dw.reliablemessage.observability;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.observation.Observation;
import io.micrometer.observation.Observation.Scope;
import io.micrometer.observation.ObservationRegistry;

import org.dw.observability.api.QuickObservationConventions;
import org.dw.observability.api.QuickObservabilityTagContext;
import org.dw.observability.api.QuickObservabilityTagCustomizer;
import org.dw.observability.autoconfigure.QuickMdcSupport;
import org.dw.reliablemessage.api.model.ReliableMessage;
import org.dw.reliablemessage.api.observability.ReliableMessageCompensationObservationContext;
import org.dw.reliablemessage.api.observability.ReliableMessageConsumeObservationContext;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationCollector;
import org.dw.reliablemessage.api.observability.ReliableMessageObservationHandle;
import org.dw.reliablemessage.api.observability.ReliableMessageSendObservationContext;
import org.dw.reliablemessage.observability.support.ReliableMessageMdcKeys;
import org.dw.reliablemessage.observability.support.ReliableMessageMetricNames;

/**
 * reliable-message Micrometer / Observation 观测收集器。
 */
public class MicrometerReliableMessageObservationCollector implements ReliableMessageObservationCollector {

    private static final String DOMAIN = "reliable-message";
    private static final String OBSERVATION_SEND = "quick.reliable.message.send";
    private static final String OBSERVATION_CONSUME = "quick.reliable.message.consume";
    private static final String OBSERVATION_COMPENSATION = "quick.reliable.message.compensation";

    private final MeterRegistry meterRegistry;
    private final ObservationRegistry observationRegistry;
    private final QuickMdcSupport mdcSupport;
    private final List<QuickObservabilityTagCustomizer> tagCustomizers;

    public MicrometerReliableMessageObservationCollector(MeterRegistry meterRegistry,
                                                         ObservationRegistry observationRegistry,
                                                         QuickMdcSupport mdcSupport,
                                                         List<QuickObservabilityTagCustomizer> tagCustomizers) {
        this.meterRegistry = meterRegistry;
        this.observationRegistry = observationRegistry;
        this.mdcSupport = mdcSupport;
        this.tagCustomizers = tagCustomizers;
    }

    @Override
    public ReliableMessageObservationHandle startSend(ReliableMessageSendObservationContext context) {
        QuickObservabilityTagContext tagContext = new QuickObservabilityTagContext(DOMAIN, OBSERVATION_SEND)
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_PROVIDER, normalize(context.provider()))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_MODE, normalize(context.mode()))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_TYPE, normalize(context.type()))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_SUBTYPE, normalize(context.subtype()))
                .highCardinalityTag("publisher", context.publisher())
                .highCardinalityTag("topic", context.topic())
                .highCardinalityTag("digest", context.digest())
                .highCardinalityTag("messageKey", context.messageKey())
                .attribute("publisher", context.publisher())
                .attribute("topic", context.topic())
                .attribute("digest", context.digest())
                .attribute("messageKey", context.messageKey());
        return new DefaultObservationHandle(
                OBSERVATION_SEND,
                ReliableMessageMetricNames.SEND_TOTAL,
                ReliableMessageMetricNames.SEND_DURATION,
                tagContext
        ) {
            @Override
            protected void recordDomainSpecificCounters(String result, Map<String, String> lowTags) {
                if (!"success".equals(result)) {
                    counter(ReliableMessageMetricNames.SEND_FAIL_TOTAL, lowTags).increment();
                }
            }
        };
    }

    @Override
    public ReliableMessageObservationHandle startConsume(ReliableMessageConsumeObservationContext context) {
        QuickObservabilityTagContext tagContext = new QuickObservabilityTagContext(DOMAIN, OBSERVATION_CONSUME)
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_PROVIDER, normalize(context.provider()))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_MODE, normalize(context.mode()))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_TYPE, "unknown")
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_SUBTYPE, "unknown")
                .highCardinalityTag("subscription", context.subscription())
                .highCardinalityTag("listenerId", context.listenerId())
                .highCardinalityTag("topic", context.topic())
                .highCardinalityTag("group", context.group())
                .attribute("subscription", context.subscription())
                .attribute("listenerId", context.listenerId())
                .attribute("topic", context.topic())
                .attribute("group", context.group());
        return new DefaultObservationHandle(
                OBSERVATION_CONSUME,
                ReliableMessageMetricNames.CONSUME_TOTAL,
                ReliableMessageMetricNames.CONSUME_DURATION,
                tagContext
        ) {
            @Override
            protected void recordDomainSpecificCounters(String result, Map<String, String> lowTags) {
                if ("duplicate".equals(result)) {
                    counter(ReliableMessageMetricNames.DUPLICATE_TOTAL, lowTags).increment();
                }
                if ("decode_fail".equals(result)) {
                    counter(ReliableMessageMetricNames.DECODE_FAIL_TOTAL, lowTags).increment();
                }
                if ("handle_fail".equals(result)) {
                    counter(ReliableMessageMetricNames.HANDLE_FAIL_TOTAL, lowTags).increment();
                }
                if ("parked_duplicate".equals(result)) {
                    counter(ReliableMessageMetricNames.PARKED_DUPLICATE_TOTAL, lowTags).increment();
                }
            }
        };
    }

    @Override
    public ReliableMessageObservationHandle startCompensation(ReliableMessageCompensationObservationContext context) {
        QuickObservabilityTagContext tagContext = new QuickObservabilityTagContext(DOMAIN, OBSERVATION_COMPENSATION)
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_PROVIDER, normalize(context.provider()))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_MODE, normalize(context.action()))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_TYPE, normalize(context.type()))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_SUBTYPE, normalize(context.subtype()))
                .highCardinalityTag("topic", context.topic())
                .highCardinalityTag("digest", context.digest())
                .highCardinalityTag("messageKey", context.messageKey())
                .attribute("topic", context.topic())
                .attribute("digest", context.digest())
                .attribute("messageKey", context.messageKey());
        return new DefaultObservationHandle(
                OBSERVATION_COMPENSATION,
                null,
                null,
                tagContext
        ) {
            @Override
            protected void recordDomainSpecificCounters(String result, Map<String, String> lowTags) {
                if ("retry".equals(normalize(context.action()))) {
                    counter(ReliableMessageMetricNames.COMPENSATION_RETRY_TOTAL, lowTags).increment();
                }
            }
        };
    }

    @Override
    public void recordCompensationScan(String provider, int candidateCount) {
        QuickObservabilityTagContext tagContext = new QuickObservabilityTagContext(DOMAIN, OBSERVATION_COMPENSATION)
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_PROVIDER, normalize(provider))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_MODE, "scan")
                .attribute("candidateCount", candidateCount);
        applyCustomizers(tagContext);
        counter(ReliableMessageMetricNames.COMPENSATION_SCAN_TOTAL, tagContext.lowCardinalityTags()).increment();
    }

    @Override
    public void recordDeadLetter(String provider, String topic, String type, String subtype) {
        QuickObservabilityTagContext tagContext = new QuickObservabilityTagContext(DOMAIN, OBSERVATION_COMPENSATION)
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_PROVIDER, normalize(provider))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_MODE, "dead")
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_TYPE, normalize(type))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_SUBTYPE, normalize(subtype))
                .highCardinalityTag("topic", topic);
        applyCustomizers(tagContext);
        counter(ReliableMessageMetricNames.DEAD_TOTAL, tagContext.lowCardinalityTags()).increment();
    }

    @Override
    public void recordParked(String provider, String topic, String type, String subtype) {
        QuickObservabilityTagContext tagContext = new QuickObservabilityTagContext(DOMAIN, OBSERVATION_CONSUME)
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_PROVIDER, normalize(provider))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_MODE, "parked")
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_TYPE, normalize(type))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_SUBTYPE, normalize(subtype))
                .highCardinalityTag("topic", topic);
        applyCustomizers(tagContext);
        counter(ReliableMessageMetricNames.PARKED_TOTAL, tagContext.lowCardinalityTags()).increment();
    }

    @Override
    public void recordParkedReplay(String provider, String topic, String type, String subtype) {
        QuickObservabilityTagContext tagContext = new QuickObservabilityTagContext(DOMAIN, OBSERVATION_CONSUME)
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_PROVIDER, normalize(provider))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_MODE, "parked_replay")
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_TYPE, normalize(type))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_SUBTYPE, normalize(subtype))
                .highCardinalityTag("topic", topic);
        applyCustomizers(tagContext);
        counter(ReliableMessageMetricNames.PARKED_REPLAY_TOTAL, tagContext.lowCardinalityTags()).increment();
    }

    @Override
    public void recordParkedReplayFail(String provider, String topic, String type, String subtype) {
        QuickObservabilityTagContext tagContext = new QuickObservabilityTagContext(DOMAIN, OBSERVATION_CONSUME)
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_PROVIDER, normalize(provider))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_MODE, "parked_replay_fail")
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_TYPE, normalize(type))
                .lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_SUBTYPE, normalize(subtype))
                .highCardinalityTag("topic", topic);
        applyCustomizers(tagContext);
        counter(ReliableMessageMetricNames.PARKED_REPLAY_FAIL_TOTAL, tagContext.lowCardinalityTags()).increment();
    }

    private Counter counter(String name, Map<String, String> lowTags) {
        return Counter.builder(name).tags(flattenTags(lowTags)).register(meterRegistry);
    }

    private String[] flattenTags(Map<String, String> tags) {
        String[] flattened = new String[tags.size() * 2];
        int index = 0;
        for (Map.Entry<String, String> entry : tags.entrySet()) {
            flattened[index++] = entry.getKey();
            flattened[index++] = entry.getValue();
        }
        return flattened;
    }

    private void applyCustomizers(QuickObservabilityTagContext tagContext) {
        tagCustomizers.forEach(customizer -> customizer.customize(tagContext));
    }

    private Map<String, String> buildCurrentMdc(QuickObservabilityTagContext tagContext) {
        Map<String, String> mdcValues = new LinkedHashMap<>();
        mdcValues.put(ReliableMessageMdcKeys.PROVIDER, normalize(tagContext.lowCardinalityTags().get(QuickObservationConventions.LOW_CARDINALITY_PROVIDER)));
        mdcValues.put(ReliableMessageMdcKeys.TOPIC, normalize(tagContext.highCardinalityTags().get("topic")));
        String listenerId = tagContext.highCardinalityTags().get("listenerId");
        if (listenerId != null && !listenerId.isBlank()) {
            mdcValues.put(ReliableMessageMdcKeys.LISTENER_ID, listenerId);
        }
        String publisher = tagContext.highCardinalityTags().get("publisher");
        if (publisher != null && !publisher.isBlank()) {
            mdcValues.put(ReliableMessageMdcKeys.PUBLISHER, publisher);
        }
        String subscription = tagContext.highCardinalityTags().get("subscription");
        if (subscription != null && !subscription.isBlank()) {
            mdcValues.put(ReliableMessageMdcKeys.SUBSCRIPTION, subscription);
        }
        String digest = tagContext.highCardinalityTags().get("digest");
        if (digest != null && !digest.isBlank()) {
            mdcValues.put(ReliableMessageMdcKeys.DIGEST, normalize(digest));
        }
        String messageKey = tagContext.highCardinalityTags().get("messageKey");
        if (messageKey != null && !messageKey.isBlank()) {
            mdcValues.put(ReliableMessageMdcKeys.MESSAGE_KEY, normalize(messageKey));
        }
        return mdcValues;
    }

    private String normalize(String value) {
        return QuickObservationConventions.normalizeTagValue(value);
    }

    private class DefaultObservationHandle implements ReliableMessageObservationHandle {

        private final String totalMetricName;
        private final String durationMetricName;
        private final Observation observation;
        private final Timer.Sample timerSample;
        private final QuickObservabilityTagContext tagContext;
        private volatile boolean started;

        private DefaultObservationHandle(String observationName,
                                         String totalMetricName,
                                         String durationMetricName,
                                         QuickObservabilityTagContext tagContext) {
            this.totalMetricName = totalMetricName;
            this.durationMetricName = durationMetricName;
            this.observation = Observation.createNotStarted(observationName, observationRegistry);
            this.timerSample = durationMetricName == null ? null : Timer.start(meterRegistry);
            this.tagContext = tagContext;
        }

        @Override
        public ObservationScope openScope() {
            if (!started) {
                observation.start();
                started = true;
            }
            Scope observationScope = observation.openScope();
            QuickMdcSupport.MdcScope mdcScope = mdcSupport.open(buildCurrentMdc(tagContext));
            return () -> {
                try {
                    mdcScope.close();
                } finally {
                    observationScope.close();
                }
            };
        }

        @Override
        public void enrichMessage(ReliableMessage<?> message) {
            if (message == null) {
                return;
            }
            tagContext.lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_TYPE, normalize(message.getType()));
            tagContext.lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_SUBTYPE, normalize(message.getSubtype()));
            tagContext.highCardinalityTag("digest", message.getDigest());
            tagContext.highCardinalityTag("messageKey", message.getMessageKey());
            tagContext.attribute("digest", message.getDigest());
            tagContext.attribute("messageKey", message.getMessageKey());
        }

        @Override
        public void stop(String result, String code, Throwable error) {
            if (!started) {
                observation.start();
                started = true;
            }
            String normalizedResult = normalize(result);
            tagContext.lowCardinalityTag(QuickObservationConventions.LOW_CARDINALITY_RESULT, normalizedResult);
            if (code != null && !code.isBlank()) {
                tagContext.attribute("code", code);
            }
            applyCustomizers(tagContext);
            tagContext.lowCardinalityTags().forEach(observation::lowCardinalityKeyValue);
            tagContext.highCardinalityTags().forEach(observation::highCardinalityKeyValue);
            if (error != null) {
                observation.error(error);
            }
            observation.stop();
            if (totalMetricName != null) {
                counter(totalMetricName, tagContext.lowCardinalityTags()).increment();
            }
            if (durationMetricName != null && timerSample != null) {
                timerSample.stop(Timer.builder(durationMetricName)
                        .tags(flattenTags(tagContext.lowCardinalityTags()))
                        .register(meterRegistry));
            }
            recordDomainSpecificCounters(normalizedResult, tagContext.lowCardinalityTags());
        }

        protected void recordDomainSpecificCounters(String result, Map<String, String> lowTags) {
        }
    }
}
